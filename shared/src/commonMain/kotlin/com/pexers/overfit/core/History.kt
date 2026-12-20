package com.pexers.overfit.core

const val HISTORY_VERSION = 2

private val ENTRY_KEY_RE = Regex("""^(\d{4}-\d{2}-\d{2})#([a-z0-9_-]{1,24})$""")

fun workoutEntryKey(date: String, workoutId: String): String {
    require(isValidDate(date)) { "Invalid date: $date" }
    val wid = workoutId.lowercase().takeIf(ITEM_ID_RE::matches) ?: "default"
    return "$date#$wid"
}

fun dateOfEntryKey(key: String): String? {
    val m = ENTRY_KEY_RE.matchEntire(key)
    if (m != null) return m.groupValues[1].takeIf(::isValidDate)
    return key.takeIf(::isValidDate)
}

fun workoutIdOfEntryKey(key: String): String {
    val m = ENTRY_KEY_RE.matchEntire(key)
    return m?.groupValues?.get(2) ?: "legacy"
}

data class LoggedSet(
    val weightKg: Double,
    val reps: Int,
    val skipped: Boolean = false,
) {
    fun toCompactList(): List<Any> = if (skipped) {
        listOf(roundKg(weightKg), reps.coerceIn(1, MAX_REPS), 1)
    } else {
        listOf(roundKg(weightKg), reps.coerceIn(1, MAX_REPS))
    }
}

data class LoggedExercise(
    val exerciseId: String,
    val sets: List<LoggedSet>,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "x" to exerciseId,
        "s" to sets.map { it.toCompactList() },
    )
}

/**
 * A single completed workout session on a calendar date.
 * Keyed by "YYYY-MM-DD#<workoutId>": re-doing the same workout on the same day overwrites it,
 * while completing distinct workouts on the same day keeps each session separate.
 */
data class WorkoutLog(
    val date: String,
    val workoutId: String,
    val day: String,
    val name: String,
    val completedAt: Long,
    val durationSec: Int,
    val exercises: List<LoggedExercise>,
) {
    val entryKey: String get() = workoutEntryKey(date, workoutId)

    fun toMap(): Map<String, Any?> = mapOf(
        "w" to day,
        "k" to workoutId,
        "n" to name,
        "t" to isoTime(completedAt),
        "d" to durationSec,
        "e" to exercises.map { it.toMap() },
    )
}

/**
 * One calendar quarter of workout history (overfit-history-YYYY-Q#.json).
 * Splitting by quarter caps Drive to at most 40 files over the 10-year retention window,
 * and day-to-day workouts only rewrite the current quarter file.
 */
data class QuarterHistory(
    val quarter: String,
    val updated: Long = 0L,
    val entries: Map<String, WorkoutLog> = emptyMap(),
    val deleted: Map<String, Long> = emptyMap(),
) {
    fun logsForDate(date: String): List<WorkoutLog> =
        entries.values.filter { it.date == date }.sortedBy { it.completedAt }

    fun logForDateAndWorkout(date: String, workoutId: String): WorkoutLog? =
        entries[workoutEntryKey(date, workoutId)]

    /**
     * Records a completed workout session. Re-doing the same workoutId on the same calendar date
     * overwrites that workout's entry; distinct workouts on the same day stay separate.
     */
    fun recordWorkout(log: WorkoutLog, now: Long = nowMillis()): QuarterHistory {
        require(isValidDate(log.date)) { "Invalid date: ${log.date}" }
        require(quarterOfDate(log.date) == quarter) { "Date ${log.date} does not belong to quarter $quarter" }
        val key = log.entryKey
        val ts = maxOf(
            now,
            log.completedAt,
            updated + 1,
            (entries[key]?.completedAt ?: 0L) + 1,
            (deleted[key] ?: 0L) + 1,
        )
        val stamped = log.copy(completedAt = ts)
        val nextEntries = LinkedHashMap(entries)
        nextEntries[key] = stamped
        val nextDeleted = LinkedHashMap(deleted)
        nextDeleted.remove(key)
        return copy(
            updated = ts,
            entries = nextEntries.entries.sortedBy { it.key }.associate { it.key to it.value },
            deleted = nextDeleted.entries.sortedBy { it.key }.associate { it.key to it.value },
        )
    }

    /** Deletes a specific workout entry (key "YYYY-MM-DD#<workoutId>") and records a sync tombstone. */
    fun deleteWorkout(entryKey: String, now: Long = nowMillis()): QuarterHistory {
        val date = dateOfEntryKey(entryKey) ?: throw IllegalArgumentException("Invalid entry key: $entryKey")
        require(quarterOfDate(date) == quarter) { "Entry $entryKey does not belong to quarter $quarter" }
        val key = workoutEntryKey(date, workoutIdOfEntryKey(entryKey))
        val prevLogTs = entries[key]?.completedAt ?: 0L
        val prevDelTs = deleted[key] ?: 0L
        val ts = maxOf(now, updated + 1, prevLogTs + 1, prevDelTs + 1)
        val nextEntries = LinkedHashMap(entries)
        nextEntries.remove(key)
        val nextDeleted = LinkedHashMap(deleted)
        nextDeleted[key] = ts
        return copy(
            updated = ts,
            entries = nextEntries.entries.sortedBy { it.key }.associate { it.key to it.value },
            deleted = nextDeleted.entries.sortedBy { it.key }.associate { it.key to it.value },
        )
    }

    fun toMap(): Map<String, Any?> = buildMap {
        put("version", HISTORY_VERSION)
        put("quarter", quarter)
        put("updated", isoTime(updated))
        put("entries", this@QuarterHistory.entries.entries.sortedBy { it.key }.associate { it.key to it.value.toMap() })
        if (deleted.isNotEmpty()) {
            put("deleted", deleted.entries.sortedBy { it.key }.associate { it.key to isoTime(it.value) })
        }
    }

    fun encode(): String = writeJson(toMap())
}

data class QuarterMerge(val history: QuarterHistory, val push: Boolean)

data class QuarterSyncPlan(
    val syncQuarters: List<String>,
    val pruneQuarters: List<String>,
)

private const val NOT_HISTORY = "Not a valid Overfit history file."

fun parseQuarterHistory(text: String): QuarterHistory {
    val raw = try {
        parseJson(text)
    } catch (_: Throwable) {
        throw OverfitDataException(NOT_HISTORY, incompatibleRemote = true)
    }
    return normalizeQuarterHistory(raw)
}

fun normalizeQuarterHistory(raw: Any?): QuarterHistory {
    val o = raw as? Map<*, *> ?: throw OverfitDataException(NOT_HISTORY, incompatibleRemote = true)
    val version = o.number("version") ?: throw OverfitDataException(NOT_HISTORY, incompatibleRemote = true)
    if (version > HISTORY_VERSION) {
        throw OverfitDataException("History saved by a newer version of Overfit. Update the app to sync.")
    }
    if (version < 1.0 || version % 1.0 != 0.0) throw OverfitDataException(NOT_HISTORY, incompatibleRemote = true)

    val quarter = o.string("quarter")?.takeIf(::isValidQuarter) ?: throw OverfitDataException(NOT_HISTORY, incompatibleRemote = true)
    val updated = parseTime(o.string("updated"))

    val entries = LinkedHashMap<String, WorkoutLog>()
    // Support both v2 ("entries": {"YYYY-MM-DD#wid": ...}) and v1 ("days": {"YYYY-MM-DD": ...}).
    val rawEntries = (o["entries"] as? Map<*, *>) ?: (o["days"] as? Map<*, *>)
    if (rawEntries != null) {
        for ((k, v) in rawEntries) {
            val rawKey = k as? String ?: continue
            val date = dateOfEntryKey(rawKey) ?: continue
            if (quarterOfDate(date) != quarter) continue
            val fallbackWid = workoutIdOfEntryKey(rawKey)
            val log = normalizeWorkoutLog(date, fallbackWid, v) ?: continue
            entries[log.entryKey] = log
        }
    }

    val deleted = LinkedHashMap<String, Long>()
    val rawDeleted = o["deleted"] as? Map<*, *>
    if (rawDeleted != null) {
        for ((k, v) in rawDeleted) {
            val rawKey = k as? String ?: continue
            val date = dateOfEntryKey(rawKey) ?: continue
            if (quarterOfDate(date) != quarter) continue
            val key = workoutEntryKey(date, workoutIdOfEntryKey(rawKey))
            val delTs = parseTime(v as? String)
            if (delTs <= 0L) continue
            val logTs = entries[key]?.completedAt ?: 0L
            if (delTs >= logTs) {
                entries.remove(key)
                deleted[key] = delTs
            }
        }
    }

    val maxEventTs = maxOf(
        updated,
        entries.values.maxOfOrNull { it.completedAt } ?: 0L,
        deleted.values.maxOrNull() ?: 0L,
    )

    return QuarterHistory(
        quarter = quarter,
        updated = maxEventTs,
        entries = entries.entries.sortedBy { it.key }.associate { it.key to it.value },
        deleted = deleted.entries.sortedBy { it.key }.associate { it.key to it.value },
    )
}

private fun normalizeWorkoutLog(date: String, fallbackWorkoutId: String, raw: Any?): WorkoutLog? {
    val o = raw as? Map<*, *> ?: return null
    val day = o.string("w")?.lowercase()?.takeIf { id -> DAYS.any { it.id == id } } ?: "mon"
    val wid = o.string("k")?.lowercase()?.takeIf(ITEM_ID_RE::matches) ?: fallbackWorkoutId
    val name = o.string("n")?.trim()?.take(60).orEmpty().ifBlank { dayLabel(day) }
    val completedAt = parseTime(o.string("t"))
    val durationSec = (o.int("d") ?: 0).coerceIn(0, 12 * 3600)
    val exercises = (o["e"] as? List<*>).orEmpty().mapNotNull { entry ->
        val m = entry as? Map<*, *> ?: return@mapNotNull null
        val rawExId = m.string("x")?.trim().orEmpty()
        if (rawExId.isEmpty()) return@mapNotNull null
        val rawVar = m.string("v")?.trim().orEmpty()
        val exId = resolveExercise(rawExId, rawVar)?.id ?: rawExId
        val sets = (m["s"] as? List<*>).orEmpty().mapNotNull { pair ->
            val arr = pair as? List<*> ?: return@mapNotNull null
            if (arr.size < 2) return@mapNotNull null
            val w = roundKg((arr[0] as? Number)?.toDouble() ?: return@mapNotNull null)
            val r = ((arr[1] as? Number)?.toDouble()?.toInt() ?: return@mapNotNull null).coerceIn(1, MAX_REPS)
            val skipped = ((arr.getOrNull(2) as? Number)?.toDouble()?.toInt() ?: 0) != 0
            LoggedSet(w, r, skipped = skipped)
        }.take(MAX_SETS_PER_EXERCISE)
        if (sets.isEmpty()) null else LoggedExercise(exId, sets)
    }.take(MAX_EXERCISES_PER_WORKOUT)
    if (exercises.isEmpty()) return null
    return WorkoutLog(
        date = date,
        workoutId = wid,
        day = day,
        name = name,
        completedAt = completedAt,
        durationSec = durationSec,
        exercises = exercises,
    )
}

/**
 * Merges a single quarter shard per workout entry key ("YYYY-MM-DD#<workoutId>") using timestamps.
 * Deletions win ties so deleted sessions stay deleted across devices; newer re-logs resurrect cleanly.
 */
fun mergeQuarterHistory(local: QuarterHistory, remote: QuarterHistory?): QuarterMerge {
    if (remote == null) {
        val push = local.entries.isNotEmpty() || local.deleted.isNotEmpty()
        return QuarterMerge(local, push = push)
    }
    require(local.quarter == remote.quarter) { "Quarter mismatch: ${local.quarter} vs ${remote.quarter}" }

    val allKeys = (local.entries.keys + remote.entries.keys + local.deleted.keys + remote.deleted.keys).sorted()
    val mergedEntries = LinkedHashMap<String, WorkoutLog>()
    val mergedDeleted = LinkedHashMap<String, Long>()

    for (key in allKeys) {
        val lLog = local.entries[key]
        val rLog = remote.entries[key]
        val lDel = local.deleted[key] ?: -1L
        val rDel = remote.deleted[key] ?: -1L

        val bestDel = maxOf(lDel, rDel)
        val bestLog = when {
            lLog != null && rLog != null -> if (lLog.completedAt >= rLog.completedAt) lLog else rLog
            else -> lLog ?: rLog
        }
        val bestLogTs = bestLog?.completedAt ?: -1L

        if (bestDel >= 0L && bestDel >= bestLogTs) {
            mergedDeleted[key] = bestDel
        } else if (bestLog != null) {
            mergedEntries[key] = bestLog
        }
    }

    val maxTs = maxOf(
        local.updated,
        remote.updated,
        mergedEntries.values.maxOfOrNull { it.completedAt } ?: 0L,
        mergedDeleted.values.maxOrNull() ?: 0L,
    )
    val merged = QuarterHistory(
        quarter = local.quarter,
        updated = maxTs,
        entries = mergedEntries,
        deleted = mergedDeleted,
    )
    val push = merged.entries != remote.entries || merged.deleted != remote.deleted
    return QuarterMerge(merged, push = push)
}

/**
 * Determines which quarter files need Drive sync (only those whose manifest timestamp differs
 * or that are missing locally) and which expired quarters (>10 years) should be pruned.
 */
fun planQuarterSync(
    localManifest: Map<String, Long>,
    remoteManifest: Map<String, Long>,
    localQuarterKeys: Set<String>,
    remoteQuarterKeys: Set<String>,
    currentQuarter: String,
): QuarterSyncPlan {
    val all = localManifest.keys + remoteManifest.keys + localQuarterKeys + remoteQuarterKeys
    val prune = all.filter { !isQuarterWithinRetention(it, currentQuarter) }.sorted()
    val toSync = all
        .filter { isQuarterWithinRetention(it, currentQuarter) }
        .filter { q ->
            val lTs = localManifest[q] ?: 0L
            val rTs = remoteManifest[q] ?: 0L
            val missingLocal = q in remoteQuarterKeys && q !in localQuarterKeys
            val missingRemote = q in localQuarterKeys && q !in remoteQuarterKeys
            lTs != rTs || missingLocal || missingRemote
        }
        .sortedByDescending { quarterIndex(it) }
    return QuarterSyncPlan(syncQuarters = toSync, pruneQuarters = prune)
}
