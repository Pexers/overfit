package com.pexers.overfit.core

const val PLAN_VERSION = 3
const val PLAN_FILE = "overfit.json"
const val MAX_WORKOUTS = 60
const val MAX_WORKOUTS_PER_DAY = 10
const val MAX_EXERCISES_PER_WORKOUT = 30
const val MAX_SETS_PER_EXERCISE = 20
const val MAX_REPS = 200

const val SORT_NEWEST = "newest"
const val SORT_OLDEST = "oldest"
const val SORT_NAME = "name"
const val SORT_SCHEDULE = "schedule"

val PLAN_SORT_OPTIONS: List<Pair<String, String>> = listOf(
    SORT_NEWEST to "Newest",
    SORT_OLDEST to "Oldest",
    SORT_NAME to "Name (A–Z)",
    SORT_SCHEDULE to "Day of week",
)

data class DayOfWeekInfo(val id: String, val label: String, val shortLabel: String)

val DAYS: List<DayOfWeekInfo> = listOf(
    DayOfWeekInfo("mon", "Monday", "Mon"),
    DayOfWeekInfo("tue", "Tuesday", "Tue"),
    DayOfWeekInfo("wed", "Wednesday", "Wed"),
    DayOfWeekInfo("thu", "Thursday", "Thu"),
    DayOfWeekInfo("fri", "Friday", "Fri"),
    DayOfWeekInfo("sat", "Saturday", "Sat"),
    DayOfWeekInfo("sun", "Sunday", "Sun"),
)

internal val DAY_IDS: Set<String> = DAYS.mapTo(LinkedHashSet()) { it.id }
internal val ITEM_ID_RE = Regex("^[a-z0-9_-]{1,24}$")

/** A single planned set with its own target weight and reps (stored compactly as `[weightKg, reps]`). */
data class PlannedSet(
    val weightKg: Double = 0.0,
    val reps: Int = 10,
) {
    fun toCompactList(): List<Any> = listOf(roundKg(weightKg), reps.coerceIn(1, MAX_REPS))
}

data class PlannedExercise(
    val id: String,
    val exerciseId: String,
    val sets: List<PlannedSet> = defaultPlannedSets(),
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "exerciseId" to exerciseId,
        "sets" to sets.map { it.toCompactList() },
    )
}

fun defaultPlannedSets(count: Int = 3, reps: Int = 10, weightKg: Double = 0.0): List<PlannedSet> =
    List(count.coerceIn(1, MAX_SETS_PER_EXERCISE)) {
        PlannedSet(weightKg = roundKg(weightKg), reps = reps.coerceIn(1, MAX_REPS))
    }

/** Compact summary label for planned sets (e.g. "3×10" when uniform, "3×8–12" when reps vary). */
fun formatPlannedSetsSummary(sets: List<PlannedSet>): String {
    if (sets.isEmpty()) return "0 sets"
    val minR = sets.minOf { it.reps }
    val maxR = sets.maxOf { it.reps }
    return if (minR == maxR) "${sets.size}×$minR" else "${sets.size}×$minR–$maxR"
}

/** A reusable workout template that can be assigned to one or multiple weekdays. */
data class WorkoutTemplate(
    val id: String,
    val name: String,
    val exercises: List<PlannedExercise> = emptyList(),
    val createdAt: Long = 0L,
) {
    fun toMap(): Map<String, Any?> = buildMap {
        put("id", id)
        put("name", name)
        put("exercises", exercises.map { it.toMap() })
        if (createdAt > 0L) put("createdAt", isoTime(createdAt))
    }
}

data class Settings(val unit: String = UNIT_KG) {
    fun toMap(): Map<String, Any?> = mapOf("unit" to normalizeUnit(unit))
}

fun emptySchedule(): Map<String, List<String>> = DAYS.associate { it.id to emptyList() }

/**
 * Synced workout library, weekly multi-workout schedule, user settings, and quarterly history manifest.
 * Stored as overfit.json in Google Drive appDataFolder and locally on each device.
 */
data class Plan(
    val updated: Long = 0L,
    val settings: Settings = Settings(),
    val workouts: List<WorkoutTemplate> = emptyList(),
    val schedule: Map<String, List<String>> = emptySchedule(),
    val quarterUpdated: Map<String, Long> = emptyMap(),
) {
    fun workout(id: String): WorkoutTemplate? = workouts.firstOrNull { it.id == id }

    fun workoutIdsForDay(dayId: String): List<String> = schedule[dayId].orEmpty()

    fun workoutsForDay(dayId: String): List<WorkoutTemplate> {
        val byId = workouts.associateBy { it.id }
        return workoutIdsForDay(dayId).mapNotNull { byId[it] }
    }

    fun daysForWorkout(workoutId: String): List<String> =
        DAYS.map { it.id }.filter { dayId -> workoutId in workoutIdsForDay(dayId) }

    fun sortedWorkouts(sortBy: String): List<WorkoutTemplate> {
        if (workouts.size <= 1) return workouts
        val indexed = workouts.withIndex()
        val ordered = when (sortBy) {
            SORT_OLDEST -> indexed.sortedWith(compareBy<IndexedValue<WorkoutTemplate>> { it.value.createdAt }.thenByDescending { it.index })
            SORT_NAME -> indexed.sortedWith(compareBy<IndexedValue<WorkoutTemplate>> { it.value.name.lowercase() }.thenBy { it.index })
            SORT_SCHEDULE -> {
                val firstDayIndex = workouts.associate { w ->
                    val idx = DAYS.indexOfFirst { d -> w.id in workoutIdsForDay(d.id) }
                    w.id to if (idx >= 0) idx else DAYS.size
                }
                indexed.sortedWith(
                    compareBy<IndexedValue<WorkoutTemplate>> { firstDayIndex[it.value.id] ?: DAYS.size }
                        .thenBy { it.value.name.lowercase() }
                        .thenBy { it.index },
                )
            }
            else -> indexed.sortedWith(compareByDescending<IndexedValue<WorkoutTemplate>> { it.value.createdAt }.thenBy { it.index })
        }
        return ordered.map { it.value }
    }

    fun touched(now: Long = nowMillis()): Plan = copy(updated = maxOf(now, updated + 1))

    fun withWorkout(workout: WorkoutTemplate, now: Long = nowMillis()): Plan {
        val clean = normalizeWorkout(workout)
        val existing = workouts.firstOrNull { it.id == clean.id }
        val next = if (existing != null) {
            val preserved = if (clean.createdAt > 0L) clean else clean.copy(createdAt = existing.createdAt)
            workouts.map { if (it.id == clean.id) preserved else it }
        } else {
            val stamped = if (clean.createdAt > 0L) clean else clean.copy(createdAt = now)
            (listOf(stamped) + workouts).take(MAX_WORKOUTS)
        }
        return copy(workouts = next).touched(now)
    }

    fun withoutWorkout(workoutId: String, now: Long = nowMillis()): Plan {
        val nextWorkouts = workouts.filterNot { it.id == workoutId }
        val nextSchedule = DAYS.associate { d ->
            d.id to workoutIdsForDay(d.id).filterNot { it == workoutId }
        }
        return copy(workouts = nextWorkouts, schedule = nextSchedule).touched(now)
    }

    /** Duplicates [workoutId] into a new unscheduled workout with fresh IDs and a unique "(copy)" name. */
    fun duplicateWorkout(workoutId: String, now: Long = nowMillis()): Plan {
        val source = workout(workoutId) ?: return this
        if (workouts.size >= MAX_WORKOUTS) return this
        val usedIds = workouts.mapTo(HashSet()) { it.id }
        var copyId: String
        do {
            copyId = "w_${newId()}"
        } while (!usedIds.add(copyId))
        val existingNames = workouts.mapTo(HashSet()) { it.name.trim().lowercase() }
        val base = source.name.trim().ifEmpty { "Workout" }
        var copyName = "${base.take(53)} (copy)"
        var n = 2
        while (copyName.lowercase() in existingNames) {
            val suffix = " (copy $n)"
            copyName = "${base.take((60 - suffix.length).coerceAtLeast(1))}$suffix"
            n += 1
        }
        val copy = WorkoutTemplate(
            id = copyId,
            name = copyName,
            exercises = source.exercises.map { ex -> ex.copy(id = newId()) },
            createdAt = now,
        )
        return copy(workouts = (listOf(copy) + workouts).take(MAX_WORKOUTS)).touched(now)
    }

    fun withDaySchedule(dayId: String, workoutIds: List<String>, now: Long = nowMillis()): Plan {
        val key = if (dayId in DAY_IDS) dayId else "mon"
        val validIds = workouts.mapTo(HashSet()) { it.id }
        val clean = workoutIds.filter { it in validIds }.distinct().take(MAX_WORKOUTS_PER_DAY)
        val nextSchedule = DAYS.associate { d ->
            d.id to if (d.id == key) clean else workoutIdsForDay(d.id)
        }
        return copy(schedule = nextSchedule).touched(now)
    }

    fun withWorkoutOnDay(dayId: String, workoutId: String, assigned: Boolean, now: Long = nowMillis()): Plan {
        val current = workoutIdsForDay(dayId)
        val next = if (assigned) {
            if (workoutId in current) current else current + workoutId
        } else {
            current.filterNot { it == workoutId }
        }
        return withDaySchedule(dayId, next, now)
    }

    fun withUnit(unit: String, now: Long = nowMillis()): Plan =
        copy(settings = settings.copy(unit = normalizeUnit(unit))).touched(now)

    fun withQuarterUpdated(quarter: String, timestamp: Long, currentQuarter: String): Plan {
        val next = LinkedHashMap<String, Long>()
        for ((q, ts) in quarterUpdated) {
            if (isQuarterWithinRetention(q, currentQuarter)) next[q] = ts
        }
        if (isQuarterWithinRetention(quarter, currentQuarter)) {
            next[quarter] = maxOf(timestamp, next[quarter] ?: 0L)
        }
        val sorted = next.entries.sortedByDescending { quarterIndex(it.key) }.associate { it.key to it.value }
        return copy(quarterUpdated = sorted)
    }

    fun pruneQuarters(currentQuarter: String): Plan {
        val kept = quarterUpdated
            .filterKeys { isQuarterWithinRetention(it, currentQuarter) }
            .entries.sortedByDescending { quarterIndex(it.key) }
            .associate { it.key to it.value }
        return copy(quarterUpdated = kept)
    }

    fun toMap(): Map<String, Any?> = buildMap {
        put("version", PLAN_VERSION)
        put("updated", isoTime(updated))
        put("settings", settings.toMap())
        put("workouts", workouts.map { it.toMap() })
        put("schedule", DAYS.associate { d -> d.id to workoutIdsForDay(d.id) })
        put(
            "quarters",
            quarterUpdated.entries
                .sortedByDescending { quarterIndex(it.key) }
                .associate { it.key to isoTime(it.value) },
        )
    }

    fun encode(): String = writeJson(toMap())
}

data class PlanMerge(val plan: Plan, val push: Boolean)

class OverfitDataException(
    message: String,
    val incompatibleRemote: Boolean = false,
) : Exception(message)

fun dayLabel(id: String): String = DAYS.firstOrNull { it.id == id }?.label ?: id

fun newId(): String = secureRandomBytes(8).joinToString("") { ((it.toInt() and 0xFF) % 36).toString(36) }

internal expect fun secureRandomBytes(size: Int): ByteArray

private const val NOT_A_PLAN = "Not a valid Overfit workout file."

fun parsePlan(text: String): Plan {
    val raw = try {
        parseJson(text)
    } catch (_: Throwable) {
        throw OverfitDataException(NOT_A_PLAN, incompatibleRemote = true)
    }
    return normalizePlan(raw)
}

fun jsonSchemaVersion(text: String): Int? = try {
    val o = parseJson(text) as? Map<*, *>
    (o?.get("version") as? Number)?.toDouble()?.toInt()
} catch (_: Throwable) {
    null
}

fun normalizePlan(raw: Any?): Plan {
    val o = raw as? Map<*, *> ?: throw OverfitDataException(NOT_A_PLAN, incompatibleRemote = true)
    val version = o.number("version") ?: throw OverfitDataException(NOT_A_PLAN, incompatibleRemote = true)
    if (version > PLAN_VERSION) {
        throw OverfitDataException("Saved by a newer version of Overfit. Update the app to sync.")
    }
    if (version < 1.0 || version % 1.0 != 0.0) {
        throw OverfitDataException(NOT_A_PLAN, incompatibleRemote = true)
    }

    val s = o["settings"] as? Map<*, *>
    val settings = Settings(unit = normalizeUnit(s?.string("unit")))

    val workouts = ArrayList<WorkoutTemplate>()
    val scheduleMap = LinkedHashMap<String, List<String>>()

    if (version.toInt() == 1 && o["workouts"] == null) {
        // Seamless v1 -> v3 migration: turn each non-empty v1 DayPlan into a saved WorkoutTemplate.
        val byDay = HashMap<String, List<String>>()
        for (entry in (o["week"] as? List<*>).orEmpty()) {
            val d = entry as? Map<*, *> ?: continue
            val dayId = d.string("day")?.lowercase()?.takeIf { it in DAY_IDS } ?: continue
            val name = d.string("name")?.trim()?.take(60).orEmpty().ifBlank { "${dayLabel(dayId)} Workout" }
            val seenIds = HashSet<String>()
            val exercises = (d["exercises"] as? List<*>).orEmpty()
                .mapNotNull(::normalizePlannedExercise)
                .filter { seenIds.add(it.id) }
                .take(MAX_EXERCISES_PER_WORKOUT)
            if (exercises.isNotEmpty() || d.string("name")?.trim()?.isNotEmpty() == true) {
                val wid = "w_$dayId"
                workouts += WorkoutTemplate(id = wid, name = name, exercises = exercises)
                byDay[dayId] = listOf(wid)
            }
        }
        for (d in DAYS) scheduleMap[d.id] = byDay[d.id].orEmpty()
    } else {
        val seenW = HashSet<String>()
        for (entry in (o["workouts"] as? List<*>).orEmpty()) {
            val m = entry as? Map<*, *> ?: continue
            val id = m.string("id")?.lowercase()?.takeIf(ITEM_ID_RE::matches) ?: newId()
            if (!seenW.add(id)) continue
            val name = m.string("name")?.trim()?.take(60).orEmpty().ifBlank { "Workout" }
            val seenEx = HashSet<String>()
            val exercises = (m["exercises"] as? List<*>).orEmpty()
                .mapNotNull(::normalizePlannedExercise)
                .filter { seenEx.add(it.id) }
                .take(MAX_EXERCISES_PER_WORKOUT)
            val createdAt = parseTime(m.string("createdAt"))
            workouts += WorkoutTemplate(id = id, name = name, exercises = exercises, createdAt = createdAt)
            if (workouts.size >= MAX_WORKOUTS) break
        }
        val validIds = workouts.mapTo(HashSet()) { it.id }
        val rawSched = o["schedule"] as? Map<*, *>
        for (d in DAYS) {
            val ids = (rawSched?.get(d.id) as? List<*>).orEmpty()
                .mapNotNull { (it as? String)?.lowercase() }
                .filter { it in validIds }
                .distinct()
                .take(MAX_WORKOUTS_PER_DAY)
            scheduleMap[d.id] = ids
        }
    }

    val qMap = LinkedHashMap<String, Long>()
    val rawQuarters = o["quarters"] as? Map<*, *>
    if (rawQuarters != null) {
        for ((k, v) in rawQuarters) {
            val q = k as? String ?: continue
            if (!isValidQuarter(q)) continue
            val ts = parseTime(v as? String)
            if (ts > 0L) qMap[q] = ts
        }
    }
    val sortedQuarters = qMap.entries
        .sortedByDescending { quarterIndex(it.key) }
        .take(MAX_HISTORY_QUARTERS)
        .associate { it.key to it.value }

    return Plan(
        updated = parseTime(o.string("updated")),
        settings = settings,
        workouts = workouts,
        schedule = scheduleMap,
        quarterUpdated = sortedQuarters,
    )
}

fun normalizePlannedExercise(raw: Any?): PlannedExercise? {
    val o = raw as? Map<*, *> ?: return null
    val rawId = o.string("exerciseId")?.trim().orEmpty()
    val meta = resolveExercise(rawId, o.string("variant")) ?: return null
    val id = o.string("id")?.lowercase()?.takeIf(ITEM_ID_RE::matches) ?: newId()
    val rawSets = o["sets"]
    val sets = when (rawSets) {
        is List<*> -> rawSets
            .mapNotNull { item ->
                val arr = item as? List<*> ?: return@mapNotNull null
                if (arr.size < 2) return@mapNotNull null
                val rawW = (arr[0] as? Number)?.toDouble() ?: return@mapNotNull null
                val rawR = (arr[1] as? Number)?.toDouble()?.toInt() ?: return@mapNotNull null
                PlannedSet(
                    weightKg = if (meta.weighted) roundKg(rawW) else 0.0,
                    reps = rawR.coerceIn(1, MAX_REPS),
                )
            }
            .take(MAX_SETS_PER_EXERCISE)
            .ifEmpty { defaultPlannedSets() }
        // Seamless v1/v2 -> v3 migration: expand uniform (sets, reps, weightKg) into per-set tuples.
        is Number -> defaultPlannedSets(
            count = rawSets.toDouble().toInt(),
            reps = o.int("reps") ?: 10,
            weightKg = if (meta.weighted) (o.number("weightKg") ?: 0.0) else 0.0,
        )
        else -> defaultPlannedSets()
    }
    return PlannedExercise(
        id = id,
        exerciseId = meta.id,
        sets = sets,
    )
}

private fun normalizeWorkout(workout: WorkoutTemplate): WorkoutTemplate {
    val wid = workout.id.lowercase().takeIf(ITEM_ID_RE::matches) ?: newId()
    val seen = HashSet<String>()
    val exercises = workout.exercises
        .mapNotNull { item ->
            val meta = resolveExercise(item.exerciseId) ?: return@mapNotNull null
            val eid = item.id.lowercase()
            val cleanSets = item.sets
                .take(MAX_SETS_PER_EXERCISE)
                .map { s ->
                    PlannedSet(
                        weightKg = if (meta.weighted) roundKg(s.weightKg) else 0.0,
                        reps = s.reps.coerceIn(1, MAX_REPS),
                    )
                }
                .ifEmpty { defaultPlannedSets() }
            item.copy(
                id = if (ITEM_ID_RE.matches(eid) && seen.add(eid)) eid else newId().also { nid -> seen.add(nid) },
                exerciseId = meta.id,
                sets = cleanSets,
            )
        }
        .take(MAX_EXERCISES_PER_WORKOUT)
    return WorkoutTemplate(
        id = wid,
        name = workout.name.trim().take(60).ifBlank { "Workout" },
        exercises = exercises,
        createdAt = workout.createdAt.coerceAtLeast(0L),
    )
}

/**
 * Merges local and remote plans.
 * - No remote plan: upload local.
 * - First sync: preserve remote workouts & schedule, adding any local-only workouts and filling empty remote days.
 * - Otherwise: newest updated timestamp wins for workouts/schedule/settings; quarter manifests take per-quarter max.
 */
fun mergePlan(
    local: Plan,
    remote: Plan?,
    firstSync: Boolean,
    currentQuarter: String,
    now: Long = nowMillis(),
): PlanMerge {
    val cleanLocal = local.pruneQuarters(currentQuarter)
    if (remote == null) return PlanMerge(cleanLocal, push = true)
    val cleanRemote = remote.pruneQuarters(currentQuarter)

    val mergedQuarters = LinkedHashMap<String, Long>()
    for (q in (cleanLocal.quarterUpdated.keys + cleanRemote.quarterUpdated.keys)) {
        if (!isQuarterWithinRetention(q, currentQuarter)) continue
        mergedQuarters[q] = maxOf(cleanLocal.quarterUpdated[q] ?: 0L, cleanRemote.quarterUpdated[q] ?: 0L)
    }
    val sortedQuarters = mergedQuarters.entries
        .sortedByDescending { quarterIndex(it.key) }
        .take(MAX_HISTORY_QUARTERS)
        .associate { it.key to it.value }

    if (firstSync) {
        val byId = LinkedHashMap<String, WorkoutTemplate>()
        for (w in cleanRemote.workouts) byId[w.id] = w
        for (w in cleanLocal.workouts) if (w.id !in byId && byId.size < MAX_WORKOUTS) byId[w.id] = w
        val mergedWorkouts = byId.values.toList()
        val validIds = byId.keys
        val mergedSchedule = DAYS.associate { d ->
            val rIds = cleanRemote.workoutIdsForDay(d.id).filter { it in validIds }
            val lIds = cleanLocal.workoutIdsForDay(d.id).filter { it in validIds }
            d.id to if (rIds.isNotEmpty()) rIds else lIds
        }
        val contentChanged = mergedWorkouts != cleanRemote.workouts || mergedSchedule != cleanRemote.schedule
        val quartersChanged = sortedQuarters != cleanRemote.quarterUpdated
        val push = contentChanged || quartersChanged
        val merged = cleanRemote.copy(
            workouts = mergedWorkouts,
            schedule = mergedSchedule,
            quarterUpdated = sortedQuarters,
        )
        return PlanMerge(if (contentChanged) merged.touched(now) else merged, push = push)
    }

    return when {
        cleanRemote.updated > cleanLocal.updated -> {
            val merged = cleanRemote.copy(quarterUpdated = sortedQuarters)
            PlanMerge(merged, push = sortedQuarters != cleanRemote.quarterUpdated)
        }
        cleanLocal.updated > cleanRemote.updated -> {
            val merged = cleanLocal.copy(quarterUpdated = sortedQuarters)
            PlanMerge(merged, push = true)
        }
        else -> {
            val merged = cleanLocal.copy(quarterUpdated = sortedQuarters)
            PlanMerge(merged, push = sortedQuarters != cleanRemote.quarterUpdated)
        }
    }
}

// ---------- Strict Workout Mode State Machine ----------

data class ActiveSet(
    val weightKg: Double,
    val reps: Int,
    val skipped: Boolean = false,
    val extra: Boolean = false,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "weightKg" to roundKg(weightKg),
        "reps" to reps.coerceIn(0, MAX_REPS),
        "skipped" to skipped,
        "extra" to extra,
    )
}

data class ActiveExercise(
    val exerciseId: String,
    val sets: List<ActiveSet>,
    val done: Boolean = false,
) {
    val activeSets: Int get() = sets.count { !it.skipped && it.reps > 0 }

    fun toMap(): Map<String, Any?> = mapOf(
        "exerciseId" to exerciseId,
        "sets" to sets.map { it.toMap() },
        "done" to done,
    )
}

data class ActiveWorkout(
    val workoutId: String,
    val day: String,
    val name: String,
    val date: String,
    val startedAt: Long,
    val exercises: List<ActiveExercise>,
    val currentIndex: Int = 0,
) {
    val completedExercises: Int get() = exercises.count { it.done }
    val completedSets: Int get() = exercises.filter { it.done }.sumOf { it.activeSets }
    val totalSets: Int get() = exercises.sumOf { ex -> ex.sets.count { !it.skipped } }

    /** Returns the next uncompleted exercise index after [afterIndex] (wrapping around), or null if all are done. */
    fun nextUndoneIndex(afterIndex: Int = currentIndex): Int? {
        if (exercises.isEmpty()) return null
        val start = afterIndex.coerceIn(0, exercises.lastIndex)
        for (i in (start + 1) until exercises.size) {
            if (!exercises[i].done) return i
        }
        for (i in 0..start) {
            if (!exercises[i].done) return i
        }
        return null
    }

    fun toMap(): Map<String, Any?> = mapOf(
        "workoutId" to workoutId,
        "day" to day,
        "name" to name,
        "date" to date,
        "startedAt" to isoTime(startedAt),
        "currentIndex" to currentIndex.coerceIn(0, (exercises.size - 1).coerceAtLeast(0)),
        "exercises" to exercises.map { it.toMap() },
    )

    fun encode(): String = writeJson(toMap())
}

fun startWorkout(
    workout: WorkoutTemplate,
    day: String,
    date: String,
    startedAt: Long = nowMillis(),
    lastWeightsKg: Map<String, Double> = emptyMap(),
): ActiveWorkout {
    require(isValidDate(date)) { "Invalid workout date: $date" }
    require(workout.exercises.isNotEmpty()) { "Add at least one exercise before starting a workout." }
    val cleanDay = if (day in DAY_IDS) day else "mon"
    val activeExercises = workout.exercises.map { planned ->
        val meta = resolveExercise(planned.exerciseId)
        val exId = meta?.id ?: planned.exerciseId
        val weighted = meta?.weighted ?: true
        val fallbackWeight = if (weighted) lastWeightsKg[exId] ?: 0.0 else 0.0
        val plannedSets = planned.sets.ifEmpty { defaultPlannedSets() }
        val sets = plannedSets.take(MAX_SETS_PER_EXERCISE).map { ps ->
            val w = when {
                !weighted -> 0.0
                ps.weightKg > 0.0 -> ps.weightKg
                else -> fallbackWeight
            }
            ActiveSet(weightKg = roundKg(w), reps = ps.reps.coerceIn(1, MAX_REPS), skipped = false)
        }
        ActiveExercise(exerciseId = exId, sets = sets, done = false)
    }
    return ActiveWorkout(
        workoutId = workout.id,
        day = cleanDay,
        name = workout.name.ifBlank { dayLabel(cleanDay) },
        date = date,
        startedAt = startedAt,
        exercises = activeExercises,
        currentIndex = 0,
    )
}

fun finishWorkout(active: ActiveWorkout, finishedAt: Long = nowMillis()): WorkoutLog {
    val completedExercises = active.exercises.mapNotNull { ex ->
        if (!ex.done) return@mapNotNull null
        if (ex.sets.none { !it.skipped && it.reps > 0 }) return@mapNotNull null
        val loggedSets = ex.sets
            .filter { it.reps > 0 }
            .map { LoggedSet(roundKg(it.weightKg), it.reps.coerceIn(1, MAX_REPS), skipped = it.skipped) }
        if (loggedSets.isEmpty()) null else LoggedExercise(ex.exerciseId, loggedSets)
    }
    if (completedExercises.isEmpty()) {
        throw OverfitDataException("Complete at least one exercise before finishing the workout.")
    }
    val durationSec = ((finishedAt - active.startedAt) / 1000L).coerceIn(0L, 12L * 3600L).toInt()
    return WorkoutLog(
        date = active.date,
        workoutId = active.workoutId,
        day = active.day,
        name = active.name.trim().take(60),
        completedAt = finishedAt,
        durationSec = durationSec,
        exercises = completedExercises,
    )
}

fun parseActiveWorkout(text: String): ActiveWorkout? {
    val raw = try {
        parseJson(text)
    } catch (_: Throwable) {
        return null
    }
    return normalizeActiveWorkout(raw)
}

fun normalizeActiveWorkout(raw: Any?): ActiveWorkout? {
    val o = raw as? Map<*, *> ?: return null
    val day = o.string("day")?.lowercase()?.takeIf { it in DAY_IDS } ?: return null
    val date = o.string("date")?.takeIf(::isValidDate) ?: return null
    val startedAt = parseTime(o.string("startedAt"))
    if (startedAt <= 0L) return null
    val workoutId = o.string("workoutId")?.lowercase()?.takeIf(ITEM_ID_RE::matches) ?: "w_$day"
    val name = o.string("name")?.trim()?.take(60).orEmpty().ifBlank { dayLabel(day) }
    val exercises = (o["exercises"] as? List<*>).orEmpty().mapNotNull { item ->
        val m = item as? Map<*, *> ?: return@mapNotNull null
        val rawId = m.string("exerciseId") ?: return@mapNotNull null
        val meta = resolveExercise(rawId, m.string("variant")) ?: return@mapNotNull null
        val rawSets = (m["sets"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.take(MAX_SETS_PER_EXERCISE)
        val sets = rawSets.map { sm ->
            ActiveSet(
                weightKg = roundKg(sm.number("weightKg") ?: 0.0),
                reps = (sm.int("reps") ?: 0).coerceIn(0, MAX_REPS),
                skipped = sm.bool("skipped") ?: false,
                extra = sm.bool("extra") ?: false,
            )
        }
        val done = m.bool("done") ?: rawSets.any { it.bool("done") == true }
        if (sets.isEmpty()) null else ActiveExercise(meta.id, sets, done)
    }
    if (exercises.isEmpty()) return null
    val currentIndex = (o.int("currentIndex") ?: 0).coerceIn(0, exercises.lastIndex)
    return ActiveWorkout(
        workoutId = workoutId,
        day = day,
        name = name,
        date = date,
        startedAt = startedAt,
        exercises = exercises,
        currentIndex = currentIndex,
    )
}

