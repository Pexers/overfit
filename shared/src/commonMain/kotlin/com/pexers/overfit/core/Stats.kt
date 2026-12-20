package com.pexers.overfit.core

const val RANGE_1M = "1m"
const val RANGE_3M = "3m"
const val RANGE_6M = "6m"
const val RANGE_1Y = "1y"
const val RANGE_ALL = "all"

val STAT_RANGES: List<Pair<String, String>> = listOf(
    RANGE_1M to "1M",
    RANGE_3M to "3M",
    RANGE_6M to "6M",
    RANGE_1Y to "1Y",
    RANGE_ALL to "All",
)

data class ExercisePoint(
    val date: String,
    val maxWeightKg: Double,
    val bestRepsAtMax: Int,
    val est1RmKg: Double,
    val volumeKg: Double,
    val sets: Int,
    val isWeightPr: Boolean,
    val is1RmPr: Boolean,
    val totalReps: Int = 0,
    val isRepsPr: Boolean = false,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "date" to date,
        "maxWeightKg" to maxWeightKg,
        "bestRepsAtMax" to bestRepsAtMax,
        "est1RmKg" to est1RmKg,
        "volumeKg" to volumeKg,
        "sets" to sets,
        "totalReps" to totalReps,
        "isWeightPr" to isWeightPr,
        "is1RmPr" to is1RmPr,
        "isRepsPr" to isRepsPr,
    )
}

data class ExercisePr(
    val exerciseId: String,
    val maxWeightKg: Double,
    val repsAtMax: Int,
    val maxWeightDate: String,
    val best1RmKg: Double,
    val best1RmDate: String,
    val bestSessionVolumeKg: Double,
    val totalSessions: Int,
    val maxReps: Int = 0,
    val maxRepsDate: String = "",
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "exerciseId" to exerciseId,
        "maxWeightKg" to maxWeightKg,
        "repsAtMax" to repsAtMax,
        "maxWeightDate" to maxWeightDate,
        "best1RmKg" to best1RmKg,
        "best1RmDate" to best1RmDate,
        "bestSessionVolumeKg" to bestSessionVolumeKg,
        "totalSessions" to totalSessions,
        "maxReps" to maxReps,
        "maxRepsDate" to maxRepsDate,
    )
}

data class PeriodCount(
    val key: String,
    val label: String,
    val count: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf("key" to key, "label" to label, "count" to count)
}

data class CategoryCount(
    val category: String,
    val label: String,
    val sets: Int,
    val workouts: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "category" to category,
        "label" to label,
        "sets" to sets,
        "workouts" to workouts,
    )
}

data class StatsSummary(
    val range: String,
    val quarterCount: Int,
    val totalWorkouts: Int,
    val activeDays: Int,
    val totalSets: Int,
    val totalVolumeKg: Double,
    val currentStreakWeeks: Int,
    val prs: List<ExercisePr>,
    val series: Map<String, List<ExercisePoint>>,
    val frequency: List<PeriodCount>,
    val categories: List<CategoryCount>,
    val logs: List<WorkoutLog>,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "range" to range,
        "quarterCount" to quarterCount,
        "totalWorkouts" to totalWorkouts,
        "activeDays" to activeDays,
        "totalSets" to totalSets,
        "totalVolumeKg" to roundVolumeKg(totalVolumeKg),
        "currentStreakWeeks" to currentStreakWeeks,
        "prs" to prs.map { it.toMap() },
        "series" to series.mapValues { (_, pts) -> pts.map { it.toMap() } },
        "frequency" to frequency.map { it.toMap() },
        "categories" to categories.map { it.toMap() },
        "logs" to logs.map { log -> mapOf("entryKey" to log.entryKey, "date" to log.date) + log.toMap() },
    )
}

/** Standard Epley estimated 1RM formula (returns exact weight for 1-rep sets). */
fun epley1RmKg(weightKg: Double, reps: Int): Double {
    val w = roundKg(weightKg)
    if (w <= 0.0 || reps <= 0) return 0.0
    if (reps == 1) return w
    return roundKg(w * (1.0 + reps / 30.0))
}

/**
 * Returns the most recent non-zero logged weight per exercise. Walks quarters newest-first and
 * stops as soon as every exercise in [only] is resolved, so starting a workout rarely reads past the latest quarter.
 */
fun latestWeightsByExercise(quarters: List<QuarterHistory>, only: Set<String>? = null): Map<String, Double> {
    val result = LinkedHashMap<String, Double>()
    for (q in quarters.sortedByDescending { it.quarter }) {
        val logs = q.entries.values.sortedWith(compareByDescending<WorkoutLog> { it.date }.thenByDescending { it.completedAt })
        for (log in logs) {
            for (ex in log.exercises) {
                val id = ex.exerciseId
                if (id in result || (only != null && id !in only)) continue
                val w = ex.sets.firstOrNull { !it.skipped && it.weightKg > 0.0 }?.weightKg ?: continue
                result[id] = w
            }
        }
        if (only != null && result.size >= only.size) break
    }
    return result
}

data class WorkoutPr(
    val exerciseId: String,
    val weightKg: Double,
    val reps: Int,
    val est1RmKg: Double,
    val isWeightPr: Boolean,
    val is1RmPr: Boolean,
    val isRepsPr: Boolean = false,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "exerciseId" to exerciseId,
        "weightKg" to weightKg,
        "reps" to reps,
        "est1RmKg" to est1RmKg,
        "isWeightPr" to isWeightPr,
        "is1RmPr" to is1RmPr,
        "isRepsPr" to isRepsPr,
    )
}

/**
 * Returns detailed PR records for every exercise in [log] that set a new Weight PR,
 * Estimated 1RM PR, or (for bodyweight/weightless exercises) Max Reps PR compared to every earlier logged session.
 */
fun evaluateWorkoutPrDetails(log: WorkoutLog, quarters: List<QuarterHistory>): List<WorkoutPr> {
    val relevant = log.exercises.mapTo(HashSet()) { it.exerciseId }
    val priorMaxW = HashMap<String, Double>()
    val priorMax1Rm = HashMap<String, Double>()
    val priorMaxReps = HashMap<String, Int>()
    for (q in quarters) {
        for (entry in q.entries.values) {
            if (entry.entryKey == log.entryKey) continue
            val isEarlier = entry.date < log.date || (entry.date == log.date && entry.completedAt < log.completedAt)
            if (!isEarlier) continue
            for (ex in entry.exercises) {
                val k = ex.exerciseId
                if (k !in relevant) continue
                for (s in ex.sets) {
                    if (s.skipped) continue
                    if (s.weightKg > (priorMaxW[k] ?: 0.0)) priorMaxW[k] = s.weightKg
                    val est = epley1RmKg(s.weightKg, s.reps)
                    if (est > (priorMax1Rm[k] ?: 0.0)) priorMax1Rm[k] = est
                    if (s.reps > (priorMaxReps[k] ?: 0)) priorMaxReps[k] = s.reps
                }
            }
        }
    }
    val achieved = ArrayList<WorkoutPr>()
    val seen = HashSet<String>()
    for (ex in log.exercises) {
        val k = ex.exerciseId
        if (!seen.add(k)) continue
        val doneSets = ex.sets.filter { !it.skipped }
        if (doneSets.isEmpty()) continue
        var bestW = 0.0
        var repsAtBestW = 0
        var best1Rm = 0.0
        var weightAtBest1Rm = 0.0
        var repsAtBest1Rm = 0
        var bestReps = 0
        for (s in doneSets) {
            if (s.weightKg > bestW || (s.weightKg == bestW && s.reps > repsAtBestW)) {
                bestW = s.weightKg
                repsAtBestW = s.reps
            }
            val est = epley1RmKg(s.weightKg, s.reps)
            if (est > best1Rm || (est == best1Rm && s.weightKg > weightAtBest1Rm)) {
                best1Rm = est
                weightAtBest1Rm = s.weightKg
                repsAtBest1Rm = s.reps
            }
            if (s.reps > bestReps) bestReps = s.reps
        }
        val prevW = priorMaxW[k] ?: 0.0
        val prev1Rm = priorMax1Rm[k] ?: 0.0
        val prevReps = priorMaxReps[k] ?: 0
        val isWeightPr = bestW > prevW && bestW > 0.0
        val is1RmPr = best1Rm > prev1Rm && best1Rm > 0.0
        val isRepsPr = bestW <= 0.0 && prevW <= 0.0 && bestReps > prevReps && bestReps > 0
        if (isWeightPr || is1RmPr || isRepsPr) {
            achieved += WorkoutPr(
                exerciseId = ex.exerciseId,
                weightKg = roundKg(if (isRepsPr) 0.0 else if (isWeightPr) bestW else weightAtBest1Rm),
                reps = if (isRepsPr) bestReps else if (isWeightPr) repsAtBestW else repsAtBest1Rm,
                est1RmKg = roundKg(best1Rm),
                isWeightPr = isWeightPr,
                is1RmPr = is1RmPr,
                isRepsPr = isRepsPr,
            )
        }
    }
    return achieved
}

/**
 * Returns the exercise IDs where [log] set a new Weight PR or Estimated 1RM PR
 * compared to every earlier logged session.
 */
fun evaluateWorkoutPrs(log: WorkoutLog, quarters: List<QuarterHistory>): List<String> =
    evaluateWorkoutPrDetails(log, quarters).map { it.exerciseId }

private val MONTH_NAMES = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/**
 * Computes comprehensive PR records, exercise progression series, training frequency,
 * body-part volume distribution, and chronological workout logs from quarterly history shards.
 *
 * When multiple distinct workouts on the same calendar date include the same exercise,
 * all sets on that date aggregate into a single daily ExercisePoint so charts stay crisp,
 * daily volume captures all work, and the heaviest set/1RM wins the day's PR.
 */
fun computeStats(
    quarters: List<QuarterHistory>,
    range: String = RANGE_ALL,
    today: String,
): StatsSummary {
    val cleanRange = when (range) {
        RANGE_1M, RANGE_3M, RANGE_6M, RANGE_1Y, RANGE_ALL -> range
        else -> RANGE_ALL
    }
    val cutoffDate = when (cleanRange) {
        RANGE_1M -> subtractMonths(today, 1)
        RANGE_3M -> subtractMonths(today, 3)
        RANGE_6M -> subtractMonths(today, 6)
        RANGE_1Y -> subtractMonths(today, 12)
        else -> "0000-00-00"
    }

    val nonEmptyQuarters = quarters.count { it.entries.isNotEmpty() }
    val allChronological = quarters
        .flatMap { it.entries.values }
        .filter { it.date >= cutoffDate && it.date <= today }
        .sortedWith(compareBy<WorkoutLog> { it.date }.thenBy { it.completedAt }.thenBy { it.workoutId })

    var totalSets = 0
    var totalVolumeKg = 0.0

    val catSets = LinkedHashMap<String, Int>()
    val catEntryKeys = LinkedHashMap<String, MutableSet<String>>()
    val periodCounts = LinkedHashMap<String, Int>()
    val spanDays = if (allChronological.size >= 2) {
        epochDay(allChronological.last().date) - epochDay(allChronological.first().date)
    } else 0L
    val useQuartersForFreq = cleanRange == RANGE_ALL && spanDays > 365L

    // Aggregate per (date, exerciseId) so overlapping exercises across multiple same-day workouts combine cleanly.
    val setsByDateAndExercise = LinkedHashMap<String, LinkedHashMap<String, MutableList<LoggedSet>>>()

    for (log in allChronological) {
        val periodKey = if (useQuartersForFreq) quarterOfDate(log.date) else log.date.substring(0, 7)
        periodCounts[periodKey] = (periodCounts[periodKey] ?: 0) + 1

        val dayBucket = setsByDateAndExercise.getOrPut(log.date) { LinkedHashMap() }
        for (ex in log.exercises) {
            val doneSets = ex.sets.filter { !it.skipped }
            if (doneSets.isEmpty()) continue
            val cat = exerciseById(ex.exerciseId)?.category ?: "other"
            catSets[cat] = (catSets[cat] ?: 0) + doneSets.size
            catEntryKeys.getOrPut(cat) { HashSet() }.add(log.entryKey)

            val list = dayBucket.getOrPut(ex.exerciseId) { ArrayList() }
            for (s in doneSets) {
                totalSets += 1
                totalVolumeKg += s.weightKg * s.reps
                list += s
            }
        }
    }

    val runningMaxW = HashMap<String, Double>()
    val runningMax1Rm = HashMap<String, Double>()
    val runningMaxReps = HashMap<String, Int>()
    val seriesMap = LinkedHashMap<String, MutableList<ExercisePoint>>()

    class PrAcc {
        var maxWeightKg = 0.0
        var repsAtMax = 0
        var maxWeightDate = ""
        var best1RmKg = 0.0
        var best1RmDate = ""
        var bestSessionVolumeKg = 0.0
        var totalSessions = 0
        var maxReps = 0
        var maxRepsDate = ""
    }
    val prMap = LinkedHashMap<String, PrAcc>()

    for ((date, exercisesForDay) in setsByDateAndExercise) {
        for ((exKey, sets) in exercisesForDay) {
            var dayMaxW = 0.0
            var dayBestRepsAtMax = 0
            var dayBest1Rm = 0.0
            var dayVol = 0.0
            var dayTotalReps = 0
            var dayMaxReps = 0

            for (s in sets) {
                dayVol += s.weightKg * s.reps
                dayTotalReps += s.reps
                if (s.reps > dayMaxReps) dayMaxReps = s.reps
                if (s.weightKg > dayMaxW || (s.weightKg == dayMaxW && s.reps > dayBestRepsAtMax)) {
                    dayMaxW = s.weightKg
                    dayBestRepsAtMax = s.reps
                }
                val est = epley1RmKg(s.weightKg, s.reps)
                if (est > dayBest1Rm) dayBest1Rm = est
            }

            val prevMaxW = runningMaxW[exKey] ?: 0.0
            val isWeightPr = dayMaxW > prevMaxW && dayMaxW > 0.0
            if (isWeightPr) runningMaxW[exKey] = dayMaxW

            val prevMax1Rm = runningMax1Rm[exKey] ?: 0.0
            val is1RmPr = dayBest1Rm > prevMax1Rm && dayBest1Rm > 0.0
            if (is1RmPr) runningMax1Rm[exKey] = dayBest1Rm

            val prevMaxReps = runningMaxReps[exKey] ?: 0
            val isRepsPr = dayMaxW <= 0.0 && prevMaxW <= 0.0 && dayMaxReps > prevMaxReps && dayMaxReps > 0
            if (dayMaxReps > prevMaxReps) runningMaxReps[exKey] = dayMaxReps

            seriesMap.getOrPut(exKey) { ArrayList() }.add(
                ExercisePoint(
                    date = date,
                    maxWeightKg = roundKg(dayMaxW),
                    bestRepsAtMax = dayBestRepsAtMax,
                    est1RmKg = roundKg(dayBest1Rm),
                    volumeKg = roundVolumeKg(dayVol),
                    sets = sets.size,
                    isWeightPr = isWeightPr,
                    is1RmPr = is1RmPr,
                    totalReps = dayTotalReps,
                    isRepsPr = isRepsPr,
                ),
            )

            val acc = prMap.getOrPut(exKey) { PrAcc() }
            acc.totalSessions += 1
            if (dayMaxW > acc.maxWeightKg || (dayMaxW == acc.maxWeightKg && dayBestRepsAtMax > acc.repsAtMax)) {
                acc.maxWeightKg = roundKg(dayMaxW)
                acc.repsAtMax = dayBestRepsAtMax
                acc.maxWeightDate = date
            }
            if (dayBest1Rm > acc.best1RmKg) {
                acc.best1RmKg = roundKg(dayBest1Rm)
                acc.best1RmDate = date
            }
            if (dayVol > acc.bestSessionVolumeKg) {
                acc.bestSessionVolumeKg = roundVolumeKg(dayVol)
            }
            if (dayMaxReps > acc.maxReps) {
                acc.maxReps = dayMaxReps
                acc.maxRepsDate = date
            }
        }
    }

    val prs = prMap.entries
        .map { (exId, a) ->
            ExercisePr(
                exerciseId = exId,
                maxWeightKg = a.maxWeightKg,
                repsAtMax = a.repsAtMax,
                maxWeightDate = a.maxWeightDate,
                best1RmKg = a.best1RmKg,
                best1RmDate = a.best1RmDate,
                bestSessionVolumeKg = a.bestSessionVolumeKg,
                totalSessions = a.totalSessions,
                maxReps = a.maxReps,
                maxRepsDate = a.maxRepsDate,
            )
        }
        .sortedByDescending { it.totalSessions }

    val frequency = periodCounts.entries
        .sortedBy { it.key }
        .takeLast(16)
        .map { (k, count) ->
            val label = if (useQuartersForFreq) {
                k.replace("-Q", " Q")
            } else {
                val month = k.substring(5, 7).toIntOrNull()?.coerceIn(1, 12) ?: 1
                "${MONTH_NAMES[month - 1]} ’${k.substring(2, 4)}"
            }
            PeriodCount(k, label, count)
        }

    val categories = CATEGORIES
        .map { c -> CategoryCount(c.id, c.label, catSets[c.id] ?: 0, catEntryKeys[c.id]?.size ?: 0) }
        .filter { it.sets > 0 }
        .sortedByDescending { it.sets }

    val allWeeks = quarters.flatMap { it.entries.values }.map { weekIndex(it.date) }.toHashSet()
    val todayWeek = weekIndex(today)
    var streak = 0
    var cursor = if (todayWeek in allWeeks) todayWeek else todayWeek - 1
    while (cursor in allWeeks) {
        streak += 1
        cursor -= 1
    }

    return StatsSummary(
        range = cleanRange,
        quarterCount = nonEmptyQuarters,
        totalWorkouts = allChronological.size,
        activeDays = setsByDateAndExercise.size,
        totalSets = totalSets,
        totalVolumeKg = roundVolumeKg(totalVolumeKg),
        currentStreakWeeks = streak,
        prs = prs,
        series = seriesMap,
        frequency = frequency,
        categories = categories,
        logs = allChronological.reversed(),
    )
}
