package com.pexers.overfit.core

const val BACKUP_VERSION = 1
const val BACKUP_TYPE = "overfit-backup"
const val SHARE_TYPE = "overfit-share"

data class BackupBundle(
    val plan: Plan,
    val quarters: Map<String, QuarterHistory>,
    val isShared: Boolean = false,
)

/**
 * Exports a portable JSON backup containing the weekly workout plan, settings,
 * and optionally all quarterly history shards (up to the 10-year limit).
 */
fun exportBackup(
    plan: Plan,
    quarters: Map<String, QuarterHistory> = emptyMap(),
    includeHistory: Boolean = true,
    now: Long = nowMillis(),
): String {
    val cleanQuarters = if (includeHistory) {
        quarters.entries
            .filter { it.value.entries.isNotEmpty() || it.value.deleted.isNotEmpty() }
            .sortedByDescending { quarterIndex(it.key) }
            .take(MAX_HISTORY_QUARTERS)
            .associate { it.key to it.value.toMap() }
    } else {
        emptyMap()
    }
    val payload = buildMap<String, Any?> {
        put("type", BACKUP_TYPE)
        put("version", BACKUP_VERSION)
        put("exportedAt", isoTime(now))
        put("plan", plan.toMap())
        if (cleanQuarters.isNotEmpty()) put("history", cleanQuarters)
    }
    return writeJson(payload)
}

/**
 * Exports a shareable workout JSON with zero history/statistics.
 * Pass [workoutId] to share only that single workout (with its assigned weekdays),
 * or `null` to share the entire workout plan.
 */
fun exportSharedWorkouts(
    plan: Plan,
    workoutId: String? = null,
    now: Long = nowMillis(),
): String {
    val workouts = if (workoutId == null) {
        plan.workouts
    } else {
        listOfNotNull(plan.workout(workoutId))
    }
    if (workoutId != null && workouts.isEmpty()) {
        throw IllegalArgumentException("Workout not found: $workoutId")
    }
    val keptIds = workouts.mapTo(HashSet()) { it.id }
    val schedule = DAYS.associate { d ->
        d.id to plan.workoutIdsForDay(d.id).filter { it in keptIds }
    }
    val sharePlan = Plan(
        updated = now,
        settings = plan.settings,
        workouts = workouts,
        schedule = schedule,
        quarterUpdated = emptyMap(),
    )
    val payload = linkedMapOf<String, Any?>(
        "type" to SHARE_TYPE,
        "version" to BACKUP_VERSION,
        "exportedAt" to isoTime(now),
        "plan" to sharePlan.toMap(),
    )
    return writeJson(payload)
}

/**
 * Adds shared workouts from [incoming] into [existing] without overwriting existing workouts
 * or touching history/statistics. Assigns fresh IDs on collision so nothing is lost.
 */
fun mergeSharedWorkouts(
    existing: Plan,
    incoming: Plan,
    now: Long = nowMillis(),
): Plan {
    val usedIds = existing.workouts.mapTo(HashSet()) { it.id }
    val addedWorkouts = ArrayList<WorkoutTemplate>()
    val idMap = LinkedHashMap<String, String>()
    for (wk in incoming.workouts) {
        if (existing.workouts.size + addedWorkouts.size >= MAX_WORKOUTS) break
        var targetId = wk.id
        if (!usedIds.add(targetId)) {
            do {
                targetId = "w_${newId()}"
            } while (!usedIds.add(targetId))
        }
        idMap[wk.id] = targetId
        val freshExercises = wk.exercises.map { ex -> ex.copy(id = newId()) }
        addedWorkouts += wk.copy(id = targetId, exercises = freshExercises, createdAt = now)
    }
    if (addedWorkouts.isEmpty()) return existing
    val nextWorkouts = (addedWorkouts + existing.workouts).take(MAX_WORKOUTS)
    val nextSchedule = DAYS.associate { d ->
        val cur = existing.workoutIdsForDay(d.id)
        val extra = incoming.workoutIdsForDay(d.id).mapNotNull { idMap[it] }
        d.id to (cur + extra).distinct().take(MAX_WORKOUTS_PER_DAY)
    }
    return existing.copy(workouts = nextWorkouts, schedule = nextSchedule).touched(now)
}

/**
 * Parses a full Overfit backup JSON, a shared workout(s) JSON (`overfit-share`),
 * or a standalone overfit.json plan file.
 */
fun parseBackup(text: String, currentQuarter: String): BackupBundle {
    val raw = try {
        parseJson(text)
    } catch (_: Throwable) {
        throw OverfitDataException("Not a valid Overfit backup file.")
    }
    val o = raw as? Map<*, *> ?: throw OverfitDataException("Not a valid Overfit backup file.")

    val type = o.string("type")
    if (type == SHARE_TYPE) {
        val version = o.number("version") ?: throw OverfitDataException("Not a valid Overfit workout file.")
        if (version > BACKUP_VERSION) {
            throw OverfitDataException("Shared workout saved by a newer version of Overfit. Update the app to import.")
        }
        val plan = normalizePlan(o["plan"]).copy(quarterUpdated = emptyMap())
        return BackupBundle(plan = plan, quarters = emptyMap(), isShared = true)
    }

    // Support direct import of overfit.json as well as full overfit-backup JSON files.
    if (type == BACKUP_TYPE) {
        val version = o.number("version") ?: throw OverfitDataException("Not a valid Overfit backup file.")
        if (version > BACKUP_VERSION) {
            throw OverfitDataException("Backup saved by a newer version of Overfit. Update the app to import.")
        }
        val plan = normalizePlan(o["plan"]).pruneQuarters(currentQuarter)
        val quarters = LinkedHashMap<String, QuarterHistory>()
        val rawHistory = o["history"] as? Map<*, *>
        if (rawHistory != null) {
            for ((k, v) in rawHistory) {
                val qKey = k as? String ?: continue
                if (!isQuarterWithinRetention(qKey, currentQuarter)) continue
                val qh = try {
                    normalizeQuarterHistory(v)
                } catch (_: OverfitDataException) {
                    continue
                }
                if (qh.quarter == qKey) quarters[qKey] = qh
            }
        }
        var syncedPlan = plan
        for ((q, qh) in quarters) {
            if (qh.updated > 0L) syncedPlan = syncedPlan.withQuarterUpdated(q, qh.updated, currentQuarter)
        }
        return BackupBundle(plan = syncedPlan, quarters = quarters, isShared = false)
    }

    val plan = normalizePlan(o).pruneQuarters(currentQuarter)
    return BackupBundle(plan = plan, quarters = emptyMap(), isShared = false)
}
