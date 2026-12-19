package com.pexers.overfit.core

const val BACKUP_VERSION = 1
const val BACKUP_TYPE = "overfit-backup"

data class BackupBundle(
    val plan: Plan,
    val quarters: Map<String, QuarterHistory>,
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
 * Parses either a full Overfit backup JSON or a standalone overfit.json plan file,
 * enforcing retention and validation rules so deleted/reinstalled apps can cleanly restore.
 */
fun parseBackup(text: String, currentQuarter: String): BackupBundle {
    val raw = try {
        parseJson(text)
    } catch (_: Throwable) {
        throw OverfitDataException("Not a valid Overfit backup file.")
    }
    val o = raw as? Map<*, *> ?: throw OverfitDataException("Not a valid Overfit backup file.")

    // Support direct import of overfit.json as well as full overfit-backup JSON files.
    if (o.string("type") == BACKUP_TYPE) {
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
        return BackupBundle(plan = syncedPlan, quarters = quarters)
    }

    val plan = normalizePlan(o).pruneQuarters(currentQuarter)
    return BackupBundle(plan = plan, quarters = emptyMap())
}
