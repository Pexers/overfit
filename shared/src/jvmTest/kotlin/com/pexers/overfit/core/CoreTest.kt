package com.pexers.overfit.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CoreTest {
    private fun fixture(name: String) = File(System.getProperty("fixtures"), name).readText()

    private val basePlan = parsePlan(fixture("plan.json"))
    private val baseQuarter = parseQuarterHistory(fixture("quarter-2026-Q4.json"))

    @Test
    fun generatedCatalogContainsTwentySevenExercisesWithTwoFramesAndGroupedAngles() {
        assertEquals(27, EXERCISES.size)
        for (ex in EXERCISES) {
            assertEquals(IMAGES_PER_EXERCISE, ex.frames.size, "Exercise ${ex.id} must have exactly 2 frames")
            assertTrue(CATEGORIES.any { it.id == ex.category }, "Category ${ex.category}")
            assertNotNull(exerciseById(ex.id))
        }
        val rdl = exerciseById("romanian-deadlift")!!
        assertEquals("Romanian Deadlift", rdl.name)
        assertEquals("legs", rdl.category)
        assertEquals("Barbell", rdl.equipment)
        assertTrue(rdl.weighted)
        assertFailsWith<IllegalArgumentException> {
            Exercise("bad", "Bad", "chest", "Barbell", listOf(ExerciseFrame("Only one", "x.webp")))
        }
        for (cat in CATEGORIES) {
            assertTrue(exercisesByCategory(cat.id).isNotEmpty(), "Category ${cat.id} should have exercises")
        }
        val bodyweightIds = EXERCISES.filter { !it.weighted }.map { it.id }.toSet()
        assertEquals(
            setOf("close-grip-push-up", "decline-crunches", "pistol-squats", "side-hip-raise"),
            bodyweightIds,
        )
        assertTrue(exerciseById("hand-grip")!!.weighted)
        assertEquals("Elastic Band", exerciseById("neck-cervical-retraction")!!.equipment)
        for (ex in EXERCISES) {
            assertTrue(!ex.equipment.equals("Bodyweight", ignoreCase = true), "${ex.id}: Bodyweight is not equipment")
            assertFalse(
                Regex("""(^|&\s*)Bench$""", RegexOption.IGNORE_CASE).containsMatchIn(ex.equipment),
                "${ex.id}: generic 'Bench' equipment is disallowed (${ex.equipment})",
            )
            assertFalse(ex.name.any { it.isDigit() || it == '°' }, "Exercise name must not include degree numbers: ${ex.name}")
        }
        assertEquals("", exerciseById("close-grip-push-up")!!.equipment)
        assertEquals("", exerciseById("pistol-squats")!!.equipment)
        assertEquals("", exerciseById("side-hip-raise")!!.equipment)

        // Dumbbell Bench Press angles are 4 standalone exercises sharing group "dumbbell-bench-press" in order 1..4.
        val dbGroup = EXERCISES.filter { it.group == "dumbbell-bench-press" }.sortedBy { it.groupOrder }
        assertEquals(
            listOf(
                "flat-dumbbell-bench-press",
                "low-incline-dumbbell-bench-press",
                "incline-dumbbell-bench-press",
                "high-incline-dumbbell-bench-press",
            ),
            dbGroup.map { it.id },
        )
        assertEquals(listOf(1, 2, 3, 4), dbGroup.map { it.groupOrder })
        assertEquals("Dumbbells & Flat Bench", exerciseById("flat-dumbbell-bench-press")!!.equipment)
        assertEquals("Dumbbells & High Incline Bench", exerciseById("high-incline-dumbbell-bench-press")!!.equipment)
    }

    @Test
    fun searchExerciseGroupsCollapsesGroupedExercisesAndFiltersByQueryAndCategory() {
        val allGroups = searchExerciseGroups("", "all")
        assertEquals(24, allGroups.size) // 23 ungrouped + 1 group of 4 bench angles = 24 picker cards
        val dbCard = allGroups.first { it.id == "dumbbell-bench-press" }
        assertEquals(4, dbCard.exercises.size)
        assertEquals("flat-dumbbell-bench-press", dbCard.exercises.first().id)
        assertEquals("high-incline-dumbbell-bench-press", dbCard.exercises.last().id)

        // Query narrowing to one angle collapses to a single-item card; query matching 3 incline angles keeps a 3-item card.
        val inclineGroups = searchExerciseGroups("incline", "chest")
        assertEquals(1, inclineGroups.size)
        assertEquals(
            listOf("low-incline-dumbbell-bench-press", "incline-dumbbell-bench-press", "high-incline-dumbbell-bench-press"),
            inclineGroups.first().exercises.map { it.id },
        )

        val highInclineGroups = searchExerciseGroups("high incline")
        assertEquals(1, highInclineGroups.size)
        assertEquals(listOf("high-incline-dumbbell-bench-press"), highInclineGroups.first().exercises.map { it.id })

        val pressChest = searchExerciseGroups("press", "chest")
        assertEquals(listOf("bench-press", "dumbbell-bench-press"), pressChest.map { it.id })

        // Verify category-then-name sorting and that equipment-only queries do NOT match.
        val categoriesInOrder = allGroups.map { categoryLabel(it.exercises.first().category) }
        assertEquals(categoriesInOrder.sorted(), categoriesInOrder)
        for (cat in CATEGORIES) {
            val catNames = allGroups
                .filter { it.exercises.first().category == cat.id }
                .map { it.exercises.first().name.lowercase() }
            assertEquals(catNames.sorted(), catNames)
        }
        assertTrue(searchExercises("plates").none { it.id == "arm-wrestling-pronation" }) // "Plates" appears only in equipment ("Belt & Plates")
        assertTrue(searchExercises("flat bench").any { it.id == "flat-dumbbell-bench-press" })
        assertTrue(searchExerciseGroups("cable").isEmpty()) // equipment-only query must not match
        assertTrue(searchExerciseGroups("nonexistent-xyz").isEmpty())
    }

    @Test
    fun legacyCombinedDumbbellPressMigratesToStandaloneAngleExerciseIdsAndTracksIndependentPrs() {
        val legacyPlan = parsePlan(
            """{"version":3,"workouts":[{"id":"w1","name":"Push","exercises":[{"id":"e1","exerciseId":"dumbbell-bench-press","variant":"incline","sets":[[25,10],[27.5,8]]},{"id":"e2","exerciseId":"dumbbell-bench-press","sets":[[30,8],[32.5,8]]}]}]}""",
        )
        assertEquals("incline-dumbbell-bench-press", legacyPlan.workouts[0].exercises[0].exerciseId)
        assertEquals("flat-dumbbell-bench-press", legacyPlan.workouts[0].exercises[1].exerciseId)

        val legacyHistory = parseQuarterHistory(
            """
            {
              "version": 2,
              "quarter": "2026-Q4",
              "updated": "2026-12-18T18:30:00.000Z",
              "entries": {
                "2026-12-10#w1": {
                  "w": "thu", "k": "w1", "n": "Push", "t": "2026-12-10T18:00:00.000Z", "d": 1200,
                  "e": [
                    { "x": "dumbbell-bench-press", "v": "incline", "s": [[25, 10]] },
                    { "x": "dumbbell-bench-press", "v": "flat", "s": [[32.5, 8]] }
                  ]
                }
              }
            }
            """.trimIndent(),
        )
        val entry = legacyHistory.entries["2026-12-10#w1"]!!
        assertEquals("incline-dumbbell-bench-press", entry.exercises[0].exerciseId)
        assertEquals("flat-dumbbell-bench-press", entry.exercises[1].exerciseId)

        val stats = computeStats(listOf(legacyHistory), range = RANGE_1Y, today = "2026-12-18")
        val inclinePr = stats.prs.first { it.exerciseId == "incline-dumbbell-bench-press" }
        val flatPr = stats.prs.first { it.exerciseId == "flat-dumbbell-bench-press" }
        assertEquals(25.0, inclinePr.maxWeightKg)
        assertEquals(32.5, flatPr.maxWeightKg)
        assertEquals(25.0, latestWeightsByExercise(listOf(legacyHistory))["incline-dumbbell-bench-press"])
        assertEquals(32.5, latestWeightsByExercise(listOf(legacyHistory))["flat-dumbbell-bench-press"])
    }

    @Test
    fun unitsAndPowerBlockPresetsConvertLosslesslyAndMatchColors() {
        assertEquals("80 kg", formatWeight(80.0, UNIT_KG))
        assertEquals("82.5 kg", formatWeight(82.5, UNIT_KG))

        val kgFrom135Lbs = toKg(135.0, UNIT_LBS)
        assertEquals("135 lbs", formatWeight(kgFrom135Lbs, UNIT_LBS))
        assertEquals(0.0, toKg(-10.0, UNIT_KG))

        assertEquals(9, WEIGHT_BANDS.size)
        assertEquals(27, WEIGHT_PRESETS.size)
        val preset50 = weightPresetForKg(toKg(50.0, UNIT_LBS))
        assertNotNull(preset50)
        assertEquals("Green", preset50.colorName)
        assertEquals("#35945B", preset50.colorHex)

        val preset25 = weightPresetForKg(toKg(25.0, UNIT_LBS))
        assertNotNull(preset25)
        assertEquals("White", preset25.colorName)
        assertTrue(preset25.needsBorder)

        assertNull(weightPresetForKg(100.0)) // 220.46 lbs is outside preset table (custom weight)
    }

    @Test
    fun planV3SupportsPerSetWeightsReusableWorkoutsAndMultiDaySchedule() {
        assertEquals(basePlan, parsePlan(basePlan.encode()))
        assertEquals(4, basePlan.workouts.size)
        assertEquals(listOf("wk_push_forearms"), basePlan.workoutIdsForDay("mon"))
        assertEquals(listOf("wk_triceps_core", "wk_grip_finisher"), basePlan.workoutIdsForDay("fri"))
        assertEquals(listOf("mon", "thu"), basePlan.daysForWorkout("wk_push_forearms"))

        // Per-set weights & reps are preserved and summarized cleanly.
        val incline = basePlan.workout("wk_push_forearms")!!.exercises[1]
        assertEquals(listOf(PlannedSet(20.0, 12), PlannedSet(22.5, 10), PlannedSet(25.0, 8)), incline.sets)
        assertEquals("3×8–12", formatPlannedSetsSummary(incline.sets))
        val uniform = basePlan.workout("wk_push_forearms")!!.exercises[2]
        assertEquals("3×10", formatPlannedSetsSummary(uniform.sets))

        // Seamless v2 -> v3 and v1 -> v3 migrations preserve workouts, schedule, and expand uniform sets.
        val migratedV2 = parsePlan(
            """{"version":2,"settings":{"unit":"lbs"},"workouts":[{"id":"wk_old","name":"Upper","exercises":[{"id":"e1","exerciseId":"bench-press","sets":4,"reps":8,"weightKg":80},{"id":"e2","exerciseId":"close-grip-push-up","sets":3,"reps":15,"weightKg":12}]}],"schedule":{"mon":["wk_old"]}}""",
        )
        assertEquals(PLAN_VERSION, jsonSchemaVersion(migratedV2.encode()))
        assertEquals("lbs", migratedV2.settings.unit)
        assertEquals(listOf("wk_old"), migratedV2.workoutIdsForDay("mon"))
        assertEquals(defaultPlannedSets(4, 8, 80.0), migratedV2.workouts[0].exercises[0].sets)
        assertEquals(defaultPlannedSets(3, 15, 0.0), migratedV2.workouts[0].exercises[1].sets)

        val migratedV1 = parsePlan(
            """{"version":1,"week":[{"day":"wed","name":"Legs","exercises":[{"id":"e1","exerciseId":"barbell-squat","sets":3,"reps":12,"weightKg":60}]}]}""",
        )
        assertEquals(PLAN_VERSION, jsonSchemaVersion(migratedV1.encode()))
        assertEquals(listOf("w_wed"), migratedV1.workoutIdsForDay("wed"))
        assertEquals(defaultPlannedSets(3, 12, 60.0), migratedV1.workouts[0].exercises[0].sets)

        // Invalid/corrupt files are flagged incompatibleRemote; future versions are never marked overwritable.
        val invalidVersion = assertFailsWith<OverfitDataException> { parsePlan("""{"version":0,"workouts":[]}""") }
        assertTrue(invalidVersion.incompatibleRemote)
        val futureErr = assertFailsWith<OverfitDataException> { parsePlan("""{"version":99,"workouts":[]}""") }
        assertTrue(futureErr.message!!.contains("newer version"))
        assertFalse(futureErr.incompatibleRemote)
        val corruptErr = assertFailsWith<OverfitDataException> { parsePlan("not json") }
        assertTrue(corruptErr.incompatibleRemote)

        // Body-weight (unweighted) exercises always normalize every set to 0 kg even if an imported plan carried weights.
        val bwPlan = parsePlan(
            """{"version":3,"workouts":[{"id":"w1","name":"BW","exercises":[{"id":"e1","exerciseId":"close-grip-push-up","sets":[[15,20],[20,18]]}]}]}""",
        )
        assertTrue(bwPlan.workouts[0].exercises[0].sets.all { it.weightKg == 0.0 })
        assertEquals(listOf(20, 18), bwPlan.workouts[0].exercises[0].sets.map { it.reps })
    }

    @Test
    fun newWorkoutsPrependWithCreatedAtAndSortByNewestOldestNameAndSchedule() {
        val withFirst = basePlan.withWorkout(
            WorkoutTemplate("wk_alpha", "Alpha Circuit"),
            now = parseTime("2026-12-19T10:00:00.000Z"),
        )
        val withSecond = withFirst.withWorkout(
            WorkoutTemplate("wk_zeta", "Zeta Strength"),
            now = parseTime("2026-12-20T10:00:00.000Z"),
        ).withDaySchedule("sun", listOf("wk_zeta"))

        // Newest workouts are prepended at index 0 and keep their createdAt across round-trips & edits.
        assertEquals("wk_zeta", withSecond.workouts.first().id)
        assertEquals("wk_alpha", withSecond.workouts[1].id)
        assertEquals(withSecond, parsePlan(withSecond.encode()))

        val edited = withSecond.withWorkout(
            withSecond.workout("wk_alpha")!!.copy(name = "Alpha Updated"),
            now = parseTime("2026-12-21T10:00:00.000Z"),
        )
        assertEquals(parseTime("2026-12-19T10:00:00.000Z"), edited.workout("wk_alpha")!!.createdAt)
        assertEquals("wk_zeta", edited.workouts.first().id)

        assertEquals("wk_zeta", edited.sortedWorkouts(SORT_NEWEST).first().id)
        assertEquals("wk_zeta", edited.sortedWorkouts(SORT_OLDEST).last().id)
        assertEquals(
            listOf("Alpha Updated", "Back, Legs & Biceps", "Grip & Arms Finisher", "Push & Forearms", "Upper Triceps & Core", "Zeta Strength"),
            edited.sortedWorkouts(SORT_NAME).map { it.name },
        )
        // Schedule order: Mon (wk_push_forearms) -> Tue (wk_triceps_core) -> Wed (wk_pull_legs) -> Fri (wk_grip_finisher) -> Sun (wk_zeta) -> Unscheduled (wk_alpha)
        assertEquals(
            listOf("wk_push_forearms", "wk_triceps_core", "wk_pull_legs", "wk_grip_finisher", "wk_zeta", "wk_alpha"),
            edited.sortedWorkouts(SORT_SCHEDULE).map { it.id },
        )
    }

    @Test
    fun planMergePreservesRemoteWorkoutsOnFirstSyncAndMergesQuarterManifests() {
        val local = Plan(
            updated = 100L,
            settings = Settings(UNIT_LBS),
            workouts = listOf(
                WorkoutTemplate(
                    "wk_local",
                    "Core & Arms",
                    listOf(PlannedExercise("loc1", "barbell-curl", defaultPlannedSets(3, 12, 30.0))),
                ),
            ),
            schedule = emptySchedule() + ("sun" to listOf("wk_local")),
            quarterUpdated = mapOf("2026-Q3" to 500L),
        )
        val first = mergePlan(local, basePlan, firstSync = true, currentQuarter = "2026-Q4", now = 9_000_000_000_000L)
        assertTrue(first.push)
        assertEquals(5, first.plan.workouts.size)
        assertEquals(listOf("wk_push_forearms"), first.plan.workoutIdsForDay("mon"))
        assertEquals(listOf("wk_local"), first.plan.workoutIdsForDay("sun"))
        assertEquals(setOf("2026-Q4", "2026-Q3"), first.plan.quarterUpdated.keys)

        val newerLocal = basePlan.withUnit(UNIT_LBS, now = basePlan.updated + 5_000L)
        val sub = mergePlan(newerLocal, basePlan, firstSync = false, currentQuarter = "2026-Q4")
        assertTrue(sub.push)
        assertEquals(UNIT_LBS, sub.plan.settings.unit)
    }

    @Test
    fun multiWorkoutPerDayOverwritesSameWorkoutIdAndKeepsDistinctWorkoutsSeparate() {
        val tricepsCore = basePlan.workout("wk_triceps_core")!!
        val active = startWorkout(tricepsCore, day = "fri", date = "2026-12-18", startedAt = 1_000L)
        assertEquals(5, active.exercises.size)
        assertEquals(4, active.exercises[0].sets.size)
        // Per-set ramping weights & reps from the workout template carry straight into active training!
        assertEquals(listOf(75.0, 80.0, 85.0, 87.5), active.exercises[0].sets.map { it.weightKg })
        assertEquals(listOf(10, 8, 8, 6), active.exercises[0].sets.map { it.reps })
        assertTrue(active.exercises[0].sets.none { it.extra })
        // Bodyweight exercises inside a workout always stay at 0 kg weight.
        val crunches = active.exercises.first { it.exerciseId == "decline-crunches" }
        assertTrue(crunches.sets.all { it.weightKg == 0.0 })

        // Sets with 0 kg in a weighted planned exercise fall back to lastWeightsKg when starting a workout.
        val push = basePlan.workout("wk_push_forearms")!!
        val activePush = startWorkout(push, day = "mon", date = "2026-12-18", startedAt = 1_000L, lastWeightsKg = mapOf("hand-grip" to 45.0))
        val handGrip = activePush.exercises.first { it.exerciseId == "hand-grip" }
        assertTrue(handGrip.sets.all { it.weightKg == 45.0 })

        // Finishing with zero completed exercises is rejected.
        assertFailsWith<OverfitDataException> { finishWorkout(active, finishedAt = 61_000L) }

        val withExtra = active.copy(
            exercises = active.exercises.mapIndexed { idx, ex ->
                if (idx == 0) {
                    ex.copy(
                        done = true,
                        sets = ex.sets.mapIndexed { sIdx, s ->
                            if (sIdx == 3) s.copy(weightKg = 250.0, skipped = true) else s
                        } + ActiveSet(weightKg = 300.0, reps = 10, skipped = true, extra = true),
                    )
                } else {
                    ex.copy(done = true)
                }
            },
        )
        // ActiveWorkout preserves extra flag on added sets through encode/parse.
        val restoredActive = parseActiveWorkout(withExtra.encode())!!
        assertFalse(restoredActive.exercises[0].sets[0].extra)
        assertTrue(restoredActive.exercises[0].sets[4].extra)

        val log = finishWorkout(withExtra, finishedAt = 3_601_000L)
        assertEquals(3600, log.durationSec)
        assertEquals("2026-12-18#wk_triceps_core", log.entryKey)
        // Skipped sets remain in the log for strikethrough display, while non-skipped sets count as completed.
        assertEquals(5, log.exercises[0].sets.size)
        assertEquals(3, log.exercises[0].sets.count { !it.skipped })
        assertEquals(2, log.exercises[0].sets.count { it.skipped })
        assertEquals(listOf(roundKg(250.0), 6, 1), log.exercises[0].sets[3].toCompactList())
        assertEquals(2, log.exercises[0].sets[0].toCompactList().size)

        // Skipped sets round-trip through quarter JSON and are excluded from PRs, stats, and latest weights.
        val updatedQ = baseQuarter.recordWorkout(log, now = parseTime("2026-12-18T21:00:00.000Z"))
        val roundTrippedQ = parseQuarterHistory(updatedQ.encode())
        val roundTrippedLog = roundTrippedQ.logForDateAndWorkout("2026-12-18", "wk_triceps_core")!!
        assertEquals(2, roundTrippedLog.exercises[0].sets.count { it.skipped })
        val prCheck = evaluateWorkoutPrDetails(roundTrippedLog, listOf(baseQuarter))
        assertFalse(prCheck.any { it.exerciseId == "bench-press" && it.weightKg >= 200.0 })
        val statsCheck = computeStats(listOf(roundTrippedQ), range = RANGE_1Y, today = "2026-12-18")
        assertTrue(statsCheck.prs.first { it.exerciseId == "bench-press" }.maxWeightKg < 200.0)
        assertTrue((latestWeightsByExercise(listOf(roundTrippedQ))["bench-press"] ?: 0.0) < 200.0)

        // Re-running wk_triceps_core on 2026-12-18 overwrites ONLY wk_triceps_core while keeping wk_grip_finisher!
        assertEquals(13, updatedQ.entries.size)
        assertEquals(2, updatedQ.logsForDate("2026-12-18").size)
        assertEquals(3600, updatedQ.logForDateAndWorkout("2026-12-18", "wk_triceps_core")!!.durationSec)
        assertNotNull(updatedQ.logForDateAndWorkout("2026-12-18", "wk_grip_finisher"))

        // Deleting a specific workout entry propagates via tombstone when merging with an older remote copy.
        val afterDelete = updatedQ.deleteWorkout("2026-12-16#wk_pull_legs", now = parseTime("2026-12-18T22:00:00.000Z"))
        assertNull(afterDelete.entries["2026-12-16#wk_pull_legs"])
        assertNotNull(afterDelete.deleted["2026-12-16#wk_pull_legs"])

        val merged = mergeQuarterHistory(afterDelete, baseQuarter)
        assertTrue(merged.push)
        assertNull(merged.history.entries["2026-12-16#wk_pull_legs"])
        assertEquals(3600, merged.history.entries["2026-12-18#wk_triceps_core"]!!.durationSec)

        // Legacy v1 quarter history ("days") migrates cleanly to v2 ("entries").
        val v1History = """
            {
              "version": 1,
              "quarter": "2026-Q4",
              "updated": "2026-12-14T19:00:00.000Z",
              "days": {
                "2026-12-14": {
                  "w": "mon",
                  "n": "Legacy Push",
                  "t": "2026-12-14T18:45:00.000Z",
                  "d": 1800,
                  "e": [{ "x": "bench-press", "s": [[80, 8]] }]
                }
              }
            }
        """.trimIndent()
        val migratedQ = parseQuarterHistory(v1History)
        assertEquals(1, migratedQ.entries.size)
        assertEquals("Legacy Push", migratedQ.entries["2026-12-14#legacy"]!!.name)
    }

    @Test
    fun quarterlyRetentionCapsHistoryAtTenYearsAndPlansMinimalSync() {
        assertEquals("2026-Q4", quarterOfDate("2026-12-18"))
        assertEquals("overfit-history-2026-Q4.json", quarterFileName("2026-Q4"))
        assertEquals("2026-Q4", quarterFromFileName("overfit-history-2026-Q4.json"))
        assertNull(quarterFromFileName("overfit.json"))

        assertTrue(isQuarterWithinRetention("2017-Q1", "2026-Q4"))
        assertFalse(isQuarterWithinRetention("2016-Q4", "2026-Q4"))

        val sync = planQuarterSync(
            localManifest = mapOf("2026-Q4" to 200L, "2026-Q3" to 100L, "2016-Q4" to 50L),
            remoteManifest = mapOf("2026-Q4" to 100L, "2026-Q3" to 100L, "2026-Q2" to 90L),
            localQuarterKeys = setOf("2026-Q4", "2026-Q3", "2016-Q4"),
            remoteQuarterKeys = setOf("2026-Q4", "2026-Q3", "2026-Q2"),
            currentQuarter = "2026-Q4",
        )
        assertEquals(listOf("2026-Q4", "2026-Q2"), sync.syncQuarters)
        assertEquals(listOf("2016-Q4"), sync.pruneQuarters)
    }

    @Test
    fun statsAggregatesSameDayOverlappingExercisesAndDetectsWeightAndRepsPrs() {
        val stats = computeStats(listOf(baseQuarter), range = RANGE_1Y, today = "2026-12-18")
        assertEquals(13, stats.totalWorkouts)
        assertEquals(12, stats.activeDays)
        assertEquals(4, stats.currentStreakWeeks)
        assertEquals(6, stats.categories.size) // all 6 body-part categories represented
        assertTrue(stats.totalVolumeKg > 25000.0)
        assertTrue(stats.prs.first { it.exerciseId == "barbell-squat" }.bestSessionVolumeKg > 1900.0)

        // Both 2026-12-18#wk_triceps_core (85x6, 85x6, 87.5x5) and 2026-12-18#wk_grip_finisher (75x10) contain bench-press.
        // Stats aggregates them into ONE daily point on 2026-12-18 with best weight 87.5 and 4 combined sets!
        val benchPr = stats.prs.first { it.exerciseId == "bench-press" }
        assertEquals(87.5, benchPr.maxWeightKg)
        assertEquals(5, benchPr.repsAtMax)
        assertEquals("2026-12-18", benchPr.maxWeightDate)
        assertEquals(epley1RmKg(82.5, 8), benchPr.best1RmKg)

        val benchSeries = stats.series["bench-press"]!!
        assertEquals(4, benchSeries.size)
        assertEquals("2026-12-18", benchSeries.last().date)
        assertEquals(87.5, benchSeries.last().maxWeightKg)
        assertEquals(4, benchSeries.last().sets)
        assertTrue(benchSeries.all { it.isWeightPr })

        // Bodyweight exercises track Reps PRs (close-grip-push-up: 40 -> 45 -> 50 -> 55 reps).
        val pushupPr = stats.prs.first { it.exerciseId == "close-grip-push-up" }
        assertEquals(0.0, pushupPr.maxWeightKg)
        assertEquals(55, pushupPr.maxReps)
        assertEquals("2026-12-14", pushupPr.maxRepsDate)
        val pushupSeries = stats.series["close-grip-push-up"]!!
        assertEquals(4, pushupSeries.size)
        assertTrue(pushupSeries.all { it.isRepsPr })
    }

    @Test
    fun statRangesFilterSmoothlyFromOneMonthToAllHistory() {
        assertEquals(listOf("1M", "3M", "6M", "1Y", "All"), STAT_RANGES.map { it.second })

        fun logOn(date: String) = WorkoutLog(
            date = date,
            day = "mon",
            workoutId = "wk",
            name = "Push",
            completedAt = 1000L,
            durationSec = 1800,
            exercises = listOf(LoggedExercise("bench-press", listOf(LoggedSet(80.0, 8)))),
        )
        val quarters = listOf(
            QuarterHistory(quarter = "2024-Q1", updated = 1L, entries = mapOf("2024-02-10#wk" to logOn("2024-02-10"))),
            QuarterHistory(quarter = "2026-Q1", updated = 2L, entries = mapOf("2026-03-10#wk" to logOn("2026-03-10"))),
            QuarterHistory(quarter = "2026-Q3", updated = 3L, entries = mapOf("2026-08-15#wk" to logOn("2026-08-15"))),
            QuarterHistory(
                quarter = "2026-Q4",
                updated = 4L,
                entries = mapOf(
                    "2026-10-20#wk" to logOn("2026-10-20"),
                    "2026-12-10#wk" to logOn("2026-12-10"),
                ),
            ),
        )

        val today = "2026-12-20"
        assertEquals(1, computeStats(quarters, RANGE_1M, today).totalWorkouts)
        assertEquals(2, computeStats(quarters, RANGE_3M, today).totalWorkouts)
        assertEquals(3, computeStats(quarters, RANGE_6M, today).totalWorkouts)
        assertEquals(4, computeStats(quarters, RANGE_1Y, today).totalWorkouts)

        val allStats = computeStats(quarters, RANGE_ALL, today)
        assertEquals(5, allStats.totalWorkouts)
        assertTrue(allStats.frequency.all { " Q" in it.label })

        // "All" stays monthly when history spans a year or less.
        val shortAll = computeStats(quarters.filter { it.quarter.startsWith("2026") }, RANGE_ALL, today)
        assertEquals(4, shortAll.totalWorkouts)
        assertTrue(shortAll.frequency.none { " Q" in it.label })

        // PR evaluation for Friday's Upper Triceps & Core detects BOTH weighted PR (bench-press 87.5kg)
        // AND bodyweight Reps PRs (decline-crunches 20 reps, side-hip-raise 32 reps).
        val friTriceps = baseQuarter.logForDateAndWorkout("2026-12-18", "wk_triceps_core")!!
        val prDetails = evaluateWorkoutPrDetails(friTriceps, listOf(baseQuarter))
        assertTrue(prDetails.any { it.exerciseId == "bench-press" && it.weightKg == 87.5 })
        assertTrue(prDetails.any { it.exerciseId == "decline-crunches" && it.weightKg == 0.0 && it.reps == 20 })
        assertTrue(prDetails.any { it.exerciseId == "side-hip-raise" && it.weightKg == 0.0 && it.reps == 32 })
    }

    @Test
    fun backupExportAndImportSupportsFullBundlePlanOnlyAndSharedWorkouts() {
        val json = exportBackup(basePlan, mapOf("2026-Q4" to baseQuarter), includeHistory = true)
        val restored = parseBackup(json, currentQuarter = "2026-Q4")
        assertFalse(restored.isShared)
        assertEquals(basePlan.workouts, restored.plan.workouts)
        assertEquals(basePlan.schedule, restored.plan.schedule)
        assertEquals(baseQuarter.entries, restored.quarters["2026-Q4"]!!.entries)

        val planOnly = parseBackup(basePlan.encode(), currentQuarter = "2026-Q4")
        assertFalse(planOnly.isShared)
        assertEquals(basePlan.workouts, planOnly.plan.workouts)
        assertTrue(planOnly.quarters.isEmpty())

        // Sharing a single workout exports only that workout and its weekdays, with zero history/quarters.
        val singleShareJson = exportSharedWorkouts(basePlan, workoutId = "wk_push_forearms")
        assertFalse(singleShareJson.contains("2026-Q4"))
        assertFalse(singleShareJson.contains("\"history\""))
        val parsedSingle = parseBackup(singleShareJson, currentQuarter = "2026-Q4")
        assertTrue(parsedSingle.isShared)
        assertTrue(parsedSingle.quarters.isEmpty())
        assertTrue(parsedSingle.plan.quarterUpdated.isEmpty())
        assertEquals(listOf("wk_push_forearms"), parsedSingle.plan.workouts.map { it.id })
        assertEquals(listOf("mon", "thu"), parsedSingle.plan.daysForWorkout("wk_push_forearms"))

        // Sharing the full plan exports all workouts and schedule without history/statistics.
        val fullShareJson = exportSharedWorkouts(basePlan, workoutId = null)
        assertFalse(fullShareJson.contains("2026-Q4"))
        val parsedFull = parseBackup(fullShareJson, currentQuarter = "2026-Q4")
        assertTrue(parsedFull.isShared)
        assertEquals(basePlan.workouts.size, parsedFull.plan.workouts.size)
        assertEquals(basePlan.schedule, parsedFull.plan.schedule)

        // Importing a shared workout merges into an existing plan without overwriting existing workouts or colliding IDs.
        val merged = mergeSharedWorkouts(basePlan, parsedSingle.plan)
        assertEquals(basePlan.workouts.size + 1, merged.workouts.size)
        val addedId = merged.workouts.first().id
        assertTrue(addedId != "wk_push_forearms")
        assertEquals(listOf("wk_push_forearms", addedId), merged.workoutIdsForDay("mon"))
        assertEquals(basePlan.quarterUpdated, merged.quarterUpdated)
    }

    @Test
    fun duplicateWorkoutClonesExercisesUnscheduledWithUniqueCopyName() {
        val dup1 = basePlan.duplicateWorkout("wk_push_forearms", now = 10_000L)
        assertEquals(basePlan.workouts.size + 1, dup1.workouts.size)
        val copy1 = dup1.workouts.first()
        val orig = basePlan.workouts.first { it.id == "wk_push_forearms" }
        assertTrue(copy1.id != orig.id)
        assertEquals("${orig.name} (copy)", copy1.name)
        assertTrue(dup1.daysForWorkout(copy1.id).isEmpty())
        assertEquals(orig.exercises.map { it.exerciseId to it.sets }, copy1.exercises.map { it.exerciseId to it.sets })
        assertTrue(copy1.exercises.map { it.id }.none { it in orig.exercises.map { e -> e.id }.toSet() })

        val dup2 = dup1.duplicateWorkout("wk_push_forearms", now = 20_000L)
        assertEquals("${orig.name} (copy 2)", dup2.workouts.first().name)
        assertEquals(basePlan, basePlan.duplicateWorkout("missing_id", now = 30_000L))
    }

    @Test
    fun semVerComparisonSupportsAutoUpdatesAndIgnoresDevBuilds() {
        assertTrue(isNewerVersion("1.0.0", "v1.0.1"))
        assertTrue(isNewerVersion("1.0.9", "v1.1.0"))
        assertTrue(isNewerVersion("1.9.9", "v2.0.0"))
        assertFalse(isNewerVersion("1.2.0", "v1.2.0"))
        assertFalse(isNewerVersion("1.2.1", "v1.2.0"))
        assertFalse(isNewerVersion("0.0.0-dev", "v1.0.0"))
        assertNull(parseSemVer("invalid"))
    }
}
