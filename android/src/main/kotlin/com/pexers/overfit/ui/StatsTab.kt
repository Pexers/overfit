package com.pexers.overfit.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pexers.overfit.R
import com.pexers.overfit.core.CATEGORIES
import com.pexers.overfit.core.EXERCISES
import com.pexers.overfit.core.QuarterHistory
import com.pexers.overfit.core.RANGE_1Y
import com.pexers.overfit.core.STAT_RANGES
import com.pexers.overfit.core.WorkoutLog
import com.pexers.overfit.core.computeStats
import com.pexers.overfit.core.exerciseById
import com.pexers.overfit.core.formatVolume
import com.pexers.overfit.core.formatWeight
import com.pexers.overfit.core.quarterOfDate

private const val HISTORY_PAGE_SIZE = 5

@Composable
fun StatsTab(
    quarters: Map<String, QuarterHistory>,
    unit: String,
    todayIso: String,
    onDeleteLog: (WorkoutLog) -> Unit,
) {
    var range by rememberSaveable { mutableStateOf(RANGE_1Y) }
    var selectedExerciseId by rememberSaveable { mutableStateOf(EXERCISES.firstOrNull()?.id.orEmpty()) }
    var metric by remember { mutableStateOf(ChartMetric.MAX_WEIGHT) }
    var prsExpanded by rememberSaveable { mutableStateOf(false) }
    var prCategory by rememberSaveable { mutableStateOf("all") }
    var quarterFilter by rememberSaveable { mutableStateOf("all") }
    var historyPage by rememberSaveable { mutableIntStateOf(1) }

    val dark = LocalOverfitDarkTheme.current
    val gold = if (dark) OverfitGoldDark else OverfitGoldLight
    val goldSoft = if (dark) OverfitGoldSoftDark else OverfitGoldSoftLight

    val summary = remember(quarters, range, todayIso) {
        computeStats(quarters.values.toList(), range = range, today = todayIso)
    }

    if (selectedExerciseId.isEmpty() || EXERCISES.none { it.id == selectedExerciseId }) {
        selectedExerciseId = summary.prs.firstOrNull()?.exerciseId ?: EXERCISES.firstOrNull()?.id.orEmpty()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header & Range Filter
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Statistics & Personal Records", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "Personal records, progression charts, and workout history.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for ((id, label) in STAT_RANGES) {
                    FilterChip(
                        selected = range == id,
                        onClick = {
                            range = id
                            historyPage = 1
                        },
                        label = { Text(label) },
                    )
                }
            }
        }

        // 2x2 KPI Cards
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiCard("Workouts", "${summary.totalWorkouts}", plural(summary.activeDays, "active day"), Modifier.weight(1f))
            KpiCard("Completed sets", "${summary.totalSets}", "${plural(summary.prs.size, "exercise")} tracked", Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiCard("Total volume", formatVolume(summary.totalVolumeKg, unit), "weight × reps", Modifier.weight(1f))
            KpiCard("Weekly streak", plural(summary.currentStreakWeeks, "week"), "in a row with a workout", Modifier.weight(1f))
        }

        // Exercise Progress & PR Chart
        val selectedEx = exerciseById(selectedExerciseId)
        val selectedPoints = summary.series[selectedExerciseId].orEmpty()
        val weightlessSelected = (selectedEx?.weighted == false) || (selectedPoints.isNotEmpty() && selectedPoints.all { it.maxWeightKg <= 0.0 })
        val effectiveMetric = if (weightlessSelected && metric == ChartMetric.EST_1RM) ChartMetric.MAX_WEIGHT else metric

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Exercise progression", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (ex in EXERCISES) {
                        FilterChip(
                            selected = selectedExerciseId == ex.id,
                            onClick = { selectedExerciseId = ex.id },
                            label = { Text(ex.name) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val metrics = if (weightlessSelected) {
                        listOf(ChartMetric.MAX_WEIGHT to "Max Reps", ChartMetric.VOLUME to "Total Reps")
                    } else {
                        ChartMetric.entries.map { it to it.label }
                    }
                    for ((m, label) in metrics) {
                        FilterChip(
                            selected = effectiveMetric == m,
                            onClick = { metric = m },
                            label = { Text(label) },
                        )
                    }
                }
                ExerciseProgressChart(
                    points = selectedPoints,
                    unit = unit,
                    metric = effectiveMetric,
                    weightless = weightlessSelected,
                )
            }
        }

        // Collapsible Personal Records with Category Filter
        val filteredPrs = remember(summary.prs, prCategory) {
            if (prCategory == "all") summary.prs
            else summary.prs.filter { exerciseById(it.exerciseId)?.category == prCategory }
        }
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { prsExpanded = !prsExpanded },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Personal records", style = MaterialTheme.typography.titleMedium)
                        Surface(shape = RoundedCornerShape(999.dp), color = goldSoft) {
                            Text(
                                "★ ${summary.prs.size}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = gold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = if (prsExpanded) "Hide" else "Show",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Icon(
                            painter = painterResource(if (prsExpanded) R.drawable.ic_up else R.drawable.ic_down),
                            contentDescription = if (prsExpanded) "Collapse personal records" else "Expand personal records",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                if (prsExpanded) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = prCategory == "all",
                            onClick = { prCategory = "all" },
                            label = { Text("All") },
                        )
                        for (cat in CATEGORIES) {
                            FilterChip(
                                selected = prCategory == cat.id,
                                onClick = { prCategory = cat.id },
                                label = { Text(cat.label) },
                            )
                        }
                    }
                    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp)) {
                        if (filteredPrs.isEmpty()) {
                            Text(
                                text = if (summary.prs.isEmpty()) {
                                    "Complete a workout in Train to start tracking personal records for each exercise."
                                } else {
                                    "No personal records in this category yet."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (pr in filteredPrs) {
                                    val ex = exerciseById(pr.exerciseId) ?: continue
                                    val selected = selectedExerciseId == pr.exerciseId
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.background,
                                        border = BorderStroke(
                                            if (selected) 1.5.dp else 1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        ),
                                        modifier = Modifier.fillMaxWidth().clickable { selectedExerciseId = pr.exerciseId },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            if (ex.frames.isNotEmpty()) {
                                                ExerciseAssetImage(
                                                    file = ex.frames.first().file,
                                                    contentDescription = ex.name,
                                                    modifier = Modifier.size(88.dp),
                                                )
                                            }
                                            Column(
                                                modifier = Modifier.weight(1f).heightIn(min = 88.dp),
                                                verticalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.Top,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Text(
                                                        ex.name,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    Surface(shape = RoundedCornerShape(999.dp), color = goldSoft) {
                                                        Text(
                                                            "★ PR",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = gold,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                        )
                                                    }
                                                }
                                                val weightless = !ex.weighted || pr.maxWeightKg <= 0.0
                                                if (weightless) {
                                                    RepsChip(reps = if (pr.maxReps > 0) pr.maxReps else pr.repsAtMax)
                                                    Text(
                                                        text = "Best set · ${pr.maxRepsDate.ifBlank { pr.maxWeightDate }} · ${plural(pr.totalSessions, "session")}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                } else {
                                                    WeightChip(weightKg = pr.maxWeightKg, unit = unit, extraText = "× ${pr.repsAtMax}")
                                                    Text(
                                                        text = "Est. 1RM ${formatWeight(pr.best1RmKg, unit)} · ${pr.maxWeightDate} · ${plural(pr.totalSessions, "session")}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Workout Frequency
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Workout frequency", style = MaterialTheme.typography.titleMedium)
                FrequencyBarChart(summary.frequency)
            }
        }

        // Sets by Body Part
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Muscle group volume", style = MaterialTheme.typography.titleMedium)
                if (summary.categories.isEmpty()) {
                    Text("No completed sets yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    val maxSets = summary.categories.maxOf { it.sets }.coerceAtLeast(1)
                    for (c in summary.categories) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(c.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(plural(c.sets, "set"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            LinearProgressIndicator(
                                progress = { c.sets.toFloat() / maxSets.toFloat() },
                                modifier = Modifier.fillMaxWidth().height(6.dp),
                            )
                        }
                    }
                }
            }
        }

        // Chronological Workout History (with easy per-session Delete)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Workout history", style = MaterialTheme.typography.titleMedium)

                val quarterKeys = remember(quarters) { quarters.keys.sortedDescending() }
                if (quarterKeys.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = quarterFilter == "all",
                            onClick = {
                                quarterFilter = "all"
                                historyPage = 1
                            },
                            label = { Text("All") },
                        )
                        for (q in quarterKeys) {
                            FilterChip(
                                selected = quarterFilter == q,
                                onClick = {
                                    quarterFilter = q
                                    historyPage = 1
                                },
                                label = { Text(q) },
                            )
                        }
                    }
                }

                val logs = remember(summary.logs, quarterFilter) {
                    if (quarterFilter == "all") {
                        summary.logs
                    } else {
                        summary.logs.filter { quarterOfDate(it.date) == quarterFilter }
                    }
                }

                val totalPages = ((logs.size + HISTORY_PAGE_SIZE - 1) / HISTORY_PAGE_SIZE).coerceAtLeast(1)
                val safePage = historyPage.coerceIn(1, totalPages)
                if (safePage != historyPage) historyPage = safePage
                val startIdx = (safePage - 1) * HISTORY_PAGE_SIZE
                val pageLogs = logs.drop(startIdx).take(HISTORY_PAGE_SIZE)

                if (logs.isEmpty()) {
                    Text(
                        "No workouts logged in this range.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "Showing ${startIdx + 1}–${startIdx + pageLogs.size} of ${plural(logs.size, "session")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    for (log in pageLogs) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = log.name.ifBlank { "Workout" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(
                                            onClick = { onDeleteLog(log) },
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(
                                                painterResource(R.drawable.ic_delete),
                                                contentDescription = "Delete workout log",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                    val setCount = log.exercises.sumOf { ex -> ex.sets.count { !it.skipped } }
                                    Text(
                                        text = buildString {
                                            append(log.date)
                                            if (log.durationSec > 0) append(" · ${formatDuration(log.durationSec.toLong())}")
                                            append(" · ${plural(setCount, "set")}")
                                            append(" · ${plural(log.exercises.size, "exercise")}")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                for (exEntry in log.exercises) {
                                    val exName = exerciseById(exEntry.exerciseId)?.name ?: exEntry.exerciseId
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(exName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        LoggedSetChipsRow(sets = exEntry.sets, unit = unit)
                                    }
                                }
                            }
                        }
                    }

                    if (totalPages > 1) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedButton(
                                onClick = { historyPage = (safePage - 1).coerceAtLeast(1) },
                                enabled = safePage > 1,
                            ) {
                                Icon(painterResource(R.drawable.ic_left), contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Prev")
                            }
                            Text(
                                text = "Page $safePage of $totalPages",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(
                                onClick = { historyPage = (safePage + 1).coerceAtMost(totalPages) },
                                enabled = safePage < totalPages,
                            ) {
                                Text("Next")
                                Spacer(Modifier.size(4.dp))
                                Icon(painterResource(R.drawable.ic_right), contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun KpiCard(label: String, value: String, sub: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
