package com.pexers.overfit.web

import com.pexers.overfit.core.ActiveWorkout
import com.pexers.overfit.core.CATEGORIES
import com.pexers.overfit.core.DAYS
import com.pexers.overfit.core.EXERCISES
import com.pexers.overfit.core.HISTORY_VERSION
import com.pexers.overfit.core.MAX_EXERCISES_PER_WORKOUT
import com.pexers.overfit.core.MAX_REPS
import com.pexers.overfit.core.MAX_SETS_PER_EXERCISE
import com.pexers.overfit.core.MAX_WORKOUTS
import com.pexers.overfit.core.IMAGES_PER_EXERCISE
import com.pexers.overfit.core.PLAN_SORT_OPTIONS
import com.pexers.overfit.core.PLAN_VERSION
import com.pexers.overfit.core.Plan
import com.pexers.overfit.core.PlannedSet
import com.pexers.overfit.core.QuarterHistory
import com.pexers.overfit.core.STAT_RANGES
import com.pexers.overfit.core.WEIGHT_BANDS
import com.pexers.overfit.core.categoryLabel
import com.pexers.overfit.core.computeStats
import com.pexers.overfit.core.dateOfEntryKey
import com.pexers.overfit.core.evaluateWorkoutPrDetails
import com.pexers.overfit.core.exerciseById
import com.pexers.overfit.core.exportBackup
import com.pexers.overfit.core.exportSharedWorkouts
import com.pexers.overfit.core.finishWorkout
import com.pexers.overfit.core.formatPlannedSetsSummary
import com.pexers.overfit.core.formatVolume
import com.pexers.overfit.core.formatWeight
import com.pexers.overfit.core.formatWeightNumber
import com.pexers.overfit.core.fromJs
import com.pexers.overfit.core.fromKg
import com.pexers.overfit.core.isQuarterWithinRetention
import com.pexers.overfit.core.latestWeightsByExercise
import com.pexers.overfit.core.mergePlan
import com.pexers.overfit.core.mergeQuarterHistory
import com.pexers.overfit.core.mergeSharedWorkouts
import com.pexers.overfit.core.newId
import com.pexers.overfit.core.normalizeActiveWorkout
import com.pexers.overfit.core.normalizePlan
import com.pexers.overfit.core.normalizeQuarterHistory
import com.pexers.overfit.core.parseBackup
import com.pexers.overfit.core.planQuarterSync
import com.pexers.overfit.core.quarterFileName
import com.pexers.overfit.core.quarterFromFileName
import com.pexers.overfit.core.quarterOfDate
import com.pexers.overfit.core.searchExerciseGroups
import com.pexers.overfit.core.searchExercises
import com.pexers.overfit.core.startWorkout
import com.pexers.overfit.core.toJs
import com.pexers.overfit.core.toKg
import com.pexers.overfit.core.weightPresetForKg

// Public JS API of web/core/overfit.mjs. The web app passes plain JSON-shaped objects.

@JsExport
fun categories(): dynamic = toJs(CATEGORIES.map { mapOf("id" to it.id, "label" to it.label) })

@JsExport
fun categoryName(id: String): String = categoryLabel(id)

@JsExport
fun exercises(): dynamic = toJs(EXERCISES.map { it.toMap() })

@JsExport
fun exercise(id: String): dynamic = exerciseById(id)?.let { toJs(it.toMap()) }

@JsExport
fun findExercises(query: String, category: String? = null): dynamic =
    toJs(searchExercises(query, category).map { it.toMap() })

@JsExport
fun findExerciseGroups(query: String, category: String? = null): dynamic =
    toJs(searchExerciseGroups(query, category).map { it.toMap() })

@JsExport
fun days(): dynamic = toJs(DAYS.map { mapOf("id" to it.id, "label" to it.label, "shortLabel" to it.shortLabel) })

@JsExport
fun statRanges(): dynamic = toJs(STAT_RANGES.map { (id, label) -> mapOf("id" to id, "label" to label) })

@JsExport
fun planSortOptions(): dynamic = toJs(PLAN_SORT_OPTIONS.map { (id, label) -> mapOf("id" to id, "label" to label) })

@JsExport
fun sortedPlanWorkouts(planRaw: dynamic, sortBy: String): dynamic {
    val plan = normalizePlan(fromJs(planRaw))
    return toJs(plan.sortedWorkouts(sortBy).map { it.toMap() })
}

@JsExport
fun weightBands(): dynamic = toJs(WEIGHT_BANDS.map { it.toMap() })

@JsExport
fun weightPresetFor(weightKg: Double): dynamic = weightPresetForKg(weightKg)?.let { toJs(it.toMap()) }

@JsExport
fun imagesPerExercise(): Int = IMAGES_PER_EXERCISE

@JsExport
fun maxSetsPerExercise(): Int = MAX_SETS_PER_EXERCISE

@JsExport
fun maxExercisesPerWorkout(): Int = MAX_EXERCISES_PER_WORKOUT

@JsExport
fun maxWorkouts(): Int = MAX_WORKOUTS

@JsExport
fun plannedSetsSummary(setsRaw: dynamic): String {
    val list = (fromJs(setsRaw) as? List<*>).orEmpty().mapNotNull { item ->
        val arr = item as? List<*> ?: return@mapNotNull null
        if (arr.size < 2) return@mapNotNull null
        val w = (arr[0] as? Number)?.toDouble() ?: 0.0
        val r = ((arr[1] as? Number)?.toDouble()?.toInt() ?: 1).coerceIn(1, MAX_REPS)
        PlannedSet(w, r)
    }
    return formatPlannedSetsSummary(list)
}

@JsExport
fun generateId(): String = newId()

@JsExport
fun convertToKg(value: Double, unit: String): Double = toKg(value, unit)

@JsExport
fun convertFromKg(kg: Double, unit: String): Double = fromKg(kg, unit)

@JsExport
fun weightText(kg: Double, unit: String): String = formatWeight(kg, unit)

@JsExport
fun weightNumberText(kg: Double, unit: String): String = formatWeightNumber(kg, unit)

@JsExport
fun volumeText(volumeKg: Double, unit: String): String = formatVolume(volumeKg, unit)

@JsExport
fun emptyPlan(): dynamic = toJs(Plan().toMap())

@JsExport
fun cleanPlan(raw: dynamic): dynamic = toJs(normalizePlan(fromJs(raw)).toMap())

@JsExport
fun planVersion(): Int = PLAN_VERSION

@JsExport
fun historyVersion(): Int = HISTORY_VERSION

@JsExport
fun touchPlan(raw: dynamic): dynamic = toJs(normalizePlan(fromJs(raw)).touched().toMap())

@JsExport
fun setPlanQuarterUpdated(planRaw: dynamic, quarter: String, updatedIso: String, currentQuarter: String): dynamic {
    val plan = normalizePlan(fromJs(planRaw))
    val ts = com.pexers.overfit.core.parseTime(updatedIso)
    return toJs(plan.withQuarterUpdated(quarter, ts, currentQuarter).toMap())
}

@JsExport
fun mergePlans(localRaw: dynamic, remoteRaw: dynamic, firstSync: Boolean, currentQuarter: String): dynamic {
    val local = normalizePlan(fromJs(localRaw))
    val remote = if (remoteRaw == null) null else normalizePlan(fromJs(remoteRaw))
    val merged = mergePlan(local, remote, firstSync, currentQuarter)
    return toJs(mapOf("plan" to merged.plan.toMap(), "push" to merged.push))
}

@JsExport
fun beginWorkout(planRaw: dynamic, workoutId: String, dayId: String, date: String, quartersRaw: dynamic): dynamic {
    val plan = normalizePlan(fromJs(planRaw))
    val workout = plan.workout(workoutId) ?: throw IllegalArgumentException("Workout not found.")
    val quarters = parseQuartersArg(quartersRaw)
    val lastWeights = latestWeightsByExercise(quarters, workout.exercises.mapTo(HashSet()) { it.exerciseId })
    return toJs(startWorkout(workout, dayId, date, lastWeightsKg = lastWeights).toMap())
}

@JsExport
fun cleanActiveWorkout(raw: dynamic): dynamic = normalizeActiveWorkout(fromJs(raw))?.let { toJs(it.toMap()) }

/**
 * Finishes an active workout, recording it into the matching quarter (overwriting same workoutId
 * on the same day while keeping different workouts on the same day separate), and reports any new PRs.
 */
@JsExport
fun completeWorkout(activeRaw: dynamic, quarterRaw: dynamic, allQuartersRaw: dynamic): dynamic {
    val active: ActiveWorkout = normalizeActiveWorkout(fromJs(activeRaw))
        ?: throw IllegalArgumentException("No active workout.")
    val log = finishWorkout(active)
    val qKey = quarterOfDate(log.date)
    val quarter = if (quarterRaw == null) QuarterHistory(qKey) else normalizeQuarterHistory(fromJs(quarterRaw))
    val allQuarters = parseQuartersArg(allQuartersRaw)
    val prDetails = evaluateWorkoutPrDetails(log, allQuarters)
    val updated = quarter.recordWorkout(log)
    val stamped = updated.entries[log.entryKey] ?: log
    return toJs(
        mapOf(
            "quarter" to updated.toMap(),
            "log" to (mapOf("entryKey" to stamped.entryKey, "date" to stamped.date) + stamped.toMap()),
            "prExerciseIds" to prDetails.map { it.exerciseId },
            "prs" to prDetails.map { it.toMap() },
        ),
    )
}

@JsExport
fun workoutPrsForDate(date: String, allQuartersRaw: dynamic): dynamic {
    val allQuarters = parseQuartersArg(allQuartersRaw)
    val targetQ = allQuarters.firstOrNull { it.quarter == quarterOfDate(date) } ?: return toJs(emptyMap<String, Any?>())
    val out = LinkedHashMap<String, Any?>()
    for (log in targetQ.logsForDate(date)) {
        out[log.entryKey] = evaluateWorkoutPrDetails(log, allQuarters).map { it.toMap() }
    }
    return toJs(out)
}

@JsExport
fun deleteWorkoutEntry(quarterRaw: dynamic, entryKey: String): dynamic {
    val date = dateOfEntryKey(entryKey) ?: throw IllegalArgumentException("Invalid entry key.")
    val qKey = quarterOfDate(date)
    val quarter = if (quarterRaw == null) QuarterHistory(qKey) else normalizeQuarterHistory(fromJs(quarterRaw))
    return toJs(quarter.deleteWorkout(entryKey).toMap())
}

@JsExport
fun emptyQuarter(quarter: String): dynamic = toJs(QuarterHistory(quarter).toMap())

@JsExport
fun cleanQuarter(raw: dynamic): dynamic = toJs(normalizeQuarterHistory(fromJs(raw)).toMap())

@JsExport
fun mergeQuarter(localRaw: dynamic, remoteRaw: dynamic): dynamic {
    val local = normalizeQuarterHistory(fromJs(localRaw))
    val remote = if (remoteRaw == null) null else normalizeQuarterHistory(fromJs(remoteRaw))
    val result = mergeQuarterHistory(local, remote)
    return toJs(mapOf("history" to result.history.toMap(), "push" to result.push))
}

@JsExport
fun quarterForDate(date: String): String = quarterOfDate(date)

@JsExport
fun quarterFile(quarter: String): String = quarterFileName(quarter)

@JsExport
fun quarterFromFile(fileName: String): String? = quarterFromFileName(fileName)

@JsExport
fun quarterInRetention(quarter: String, currentQuarter: String): Boolean =
    isQuarterWithinRetention(quarter, currentQuarter)

@JsExport
fun computeQuarterSyncPlan(
    localPlanRaw: dynamic,
    remotePlanRaw: dynamic,
    localQuarterKeys: Array<String>,
    remoteQuarterKeys: Array<String>,
    currentQuarter: String,
): dynamic {
    val localPlan = normalizePlan(fromJs(localPlanRaw))
    val remotePlan = if (remotePlanRaw == null) null else normalizePlan(fromJs(remotePlanRaw))
    val plan = planQuarterSync(
        localManifest = localPlan.quarterUpdated,
        remoteManifest = remotePlan?.quarterUpdated ?: emptyMap(),
        localQuarterKeys = localQuarterKeys.toSet(),
        remoteQuarterKeys = remoteQuarterKeys.toSet(),
        currentQuarter = currentQuarter,
    )
    return toJs(mapOf("syncQuarters" to plan.syncQuarters, "pruneQuarters" to plan.pruneQuarters))
}

@JsExport
fun statsSummary(quartersRaw: dynamic, range: String, today: String): dynamic {
    val quarters = parseQuartersArg(quartersRaw)
    return toJs(computeStats(quarters, range, today).toMap())
}

@JsExport
fun latestExerciseWeights(quartersRaw: dynamic, exerciseIds: Array<String>? = null): dynamic {
    val quarters = parseQuartersArg(quartersRaw)
    return toJs(latestWeightsByExercise(quarters, exerciseIds?.toSet()))
}

@JsExport
fun createBackupJson(planRaw: dynamic, quartersRaw: dynamic, includeHistory: Boolean): String {
    val plan = normalizePlan(fromJs(planRaw))
    val qMap = parseQuartersArg(quartersRaw).associateBy { it.quarter }
    return exportBackup(plan, qMap, includeHistory)
}

@JsExport
fun createShareJson(planRaw: dynamic, workoutId: String? = null): String {
    val plan = normalizePlan(fromJs(planRaw))
    return exportSharedWorkouts(plan, workoutId)
}

@JsExport
fun addSharedWorkouts(existingPlanRaw: dynamic, sharedPlanRaw: dynamic): dynamic {
    val existing = normalizePlan(fromJs(existingPlanRaw))
    val shared = normalizePlan(fromJs(sharedPlanRaw))
    return toJs(mergeSharedWorkouts(existing, shared).toMap())
}

@JsExport
fun duplicatePlanWorkout(planRaw: dynamic, workoutId: String): dynamic {
    val plan = normalizePlan(fromJs(planRaw))
    return toJs(plan.duplicateWorkout(workoutId).toMap())
}

@JsExport
fun importBackupJson(jsonText: String, currentQuarter: String): dynamic {
    val bundle = parseBackup(jsonText, currentQuarter)
    return toJs(
        mapOf(
            "plan" to bundle.plan.toMap(),
            "quarters" to bundle.quarters.mapValues { (_, q) -> q.toMap() },
            "isShared" to bundle.isShared,
        ),
    )
}

private fun parseQuartersArg(raw: dynamic): List<QuarterHistory> {
    if (raw == null) return emptyList()
    val list = fromJs(raw) as? List<*> ?: return emptyList()
    return list.mapNotNull { item ->
        try {
            normalizeQuarterHistory(item)
        } catch (_: Throwable) {
            null
        }
    }
}
