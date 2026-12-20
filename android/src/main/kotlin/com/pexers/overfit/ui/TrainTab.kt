package com.pexers.overfit.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pexers.overfit.R
import com.pexers.overfit.core.ActiveSet
import com.pexers.overfit.core.ActiveWorkout
import com.pexers.overfit.core.DAYS
import com.pexers.overfit.core.Exercise
import com.pexers.overfit.core.MAX_SETS_PER_EXERCISE
import com.pexers.overfit.core.Plan
import com.pexers.overfit.core.WorkoutLog
import com.pexers.overfit.core.WorkoutPr
import com.pexers.overfit.core.WorkoutTemplate
import com.pexers.overfit.core.exerciseById
import com.pexers.overfit.core.formatVolume
import com.pexers.overfit.core.formatWeight
import java.time.LocalDate
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrainTab(
    plan: Plan,
    selectedDay: String,
    todayDayId: String,
    selectedDateIso: String,
    dayLogs: List<WorkoutLog>,
    dayPrsByEntryKey: Map<String, List<WorkoutPr>>,
    activeWorkout: ActiveWorkout?,
    onSelectDay: (String) -> Unit,
    onStartWorkout: (WorkoutTemplate) -> Unit,
    onUpdateActive: (ActiveWorkout) -> Unit,
    onFinishWorkout: (ActiveWorkout) -> Unit,
    onDiscardWorkout: () -> Unit,
    onInspectExercise: (Exercise) -> Unit,
    onOpenPlan: () -> Unit,
    onOpenWeightPicker: (title: String, currentKg: Double, onSelect: (Double) -> Unit) -> Unit,
) {
    val unit = plan.settings.unit

    if (activeWorkout != null) {
        ActiveWorkoutView(
            active = activeWorkout,
            unit = unit,
            onUpdateActive = onUpdateActive,
            onFinish = onFinishWorkout,
            onDiscard = onDiscardWorkout,
            onOpenWeightPicker = onOpenWeightPicker,
        )
        return
    }

    val scheduled = remember(plan, selectedDay) { plan.workoutsForDay(selectedDay) }
    val scheduledIds = remember(scheduled) { scheduled.map { it.id }.toSet() }
    val dateLabelByDay = remember(todayDayId) {
        val today = LocalDate.now()
        val todayIdx = DAYS.indexOfFirst { it.id == todayDayId }.coerceAtLeast(0)
        DAYS.mapIndexed { idx, day ->
            val dt = today.plusDays((idx - todayIdx).toLong())
            day.id to "%02d/%02d".format(dt.dayOfMonth, dt.monthValue)
        }.toMap()
    }
    val logByWorkoutId = remember(dayLogs) { dayLogs.associateBy { it.workoutId } }
    val extraLogs = remember(dayLogs, scheduledIds) { dayLogs.filter { it.workoutId !in scheduledIds } }
    val doneCount = scheduled.count { it.id in logByWorkoutId } + extraLogs.size
    val isToday = selectedDay == todayDayId
    val dayLabel = DAYS.firstOrNull { it.id == selectedDay }?.label ?: "Today"

    val subtitle = when {
        scheduled.isNotEmpty() -> "${plural(scheduled.size, "workout")} scheduled${if (doneCount > 0) " · $doneCount done" else ""}"
        extraLogs.isNotEmpty() -> "${plural(extraLogs.size, "workout")} completed"
        else -> "Rest day — no workouts scheduled"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        WeekdayStrip(
            selectedDay = selectedDay,
            todayDayId = todayDayId,
            dateLabelByDay = dateLabelByDay,
            locked = false,
            onSelect = onSelectDay,
        )

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = if (isToday) "Today · $dayLabel" else "$dayLabel · $selectedDateIso",
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (scheduled.isNotEmpty() || extraLogs.isNotEmpty()) {
            for (wk in scheduled) {
                val log = logByWorkoutId[wk.id]
                TrainWorkoutCard(
                    workout = wk,
                    log = log,
                    prs = log?.let { dayPrsByEntryKey[it.entryKey].orEmpty() }.orEmpty(),
                    unit = unit,
                    onStart = { onStartWorkout(wk) },
                    onInspectExercise = onInspectExercise,
                )
            }
            for (log in extraLogs) {
                val wk = plan.workouts.firstOrNull { it.id == log.workoutId }
                TrainWorkoutCard(
                    workout = wk,
                    log = log,
                    prs = dayPrsByEntryKey[log.entryKey].orEmpty(),
                    unit = unit,
                    onStart = wk?.let { { onStartWorkout(it) } },
                    onInspectExercise = onInspectExercise,
                )
            }
        } else {
            val extra = remember(plan) { plan.workouts.filter { it.exercises.isNotEmpty() } }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_dumbbell), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Rest day", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Assign workouts to $dayLabel in Plan, or start any saved workout right now.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = onOpenPlan) {
                        Icon(painterResource(R.drawable.ic_plan), contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Open Plan")
                    }
                    if (extra.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            for (wk in extra) {
                                FilledTonalButton(onClick = { onStartWorkout(wk) }) {
                                    Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text(wk.name)
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
    }
}

private fun formatPrBadgeLabel(pr: WorkoutPr, unit: String): String {
    if (pr.isRepsPr || pr.weightKg <= 0.0) return "★ PR · ${pr.reps} reps"
    val w = formatWeight(pr.weightKg, unit)
    return if (!pr.isWeightPr && pr.is1RmPr) "★ PR · $w × ${pr.reps}" else "★ PR · $w"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrainWorkoutCard(
    workout: WorkoutTemplate?,
    log: WorkoutLog?,
    prs: List<WorkoutPr>,
    unit: String,
    onStart: (() -> Unit)?,
    onInspectExercise: (Exercise) -> Unit,
) {
    val dark = LocalOverfitDarkTheme.current
    val gold = if (dark) OverfitGoldDark else OverfitGoldLight
    val prByEx = remember(prs) { prs.associateBy { it.exerciseId } }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (log != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            workout?.name ?: log?.name?.ifBlank { "Workout" } ?: "Workout",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        if (log != null) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    "Done",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (prs.isNotEmpty()) {
                            Text(
                                "★ ${plural(prs.size, "PR")}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = gold,
                            )
                        }
                    }
                    val metaLine = if (log != null) {
                        val totalSets = log.exercises.sumOf { ex -> ex.sets.count { !it.skipped } }
                        val totalVolKg = log.exercises.sumOf { ex -> ex.sets.filter { !it.skipped }.sumOf { it.weightKg * it.reps } }
                        val totalReps = log.exercises.sumOf { ex -> ex.sets.filter { !it.skipped }.sumOf { it.reps } }
                        val loadStr = if (totalVolKg > 0.0) formatVolume(totalVolKg, unit) else "$totalReps reps"
                        "${formatDuration(log.durationSec.toLong())} · ${plural(totalSets, "set")} · $loadStr"
                    } else {
                        workoutSummaryLine(workout?.exercises.orEmpty())
                    }
                    Text(
                        metaLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (onStart != null) {
                    if (log != null) {
                        OutlinedButton(onClick = onStart) {
                            Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Redo")
                        }
                    } else {
                        Button(onClick = onStart) {
                            Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Start")
                        }
                    }
                }
            }

            if (log != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (ex in log.exercises) {
                        val meta = exerciseById(ex.exerciseId)
                        val pr = prByEx[ex.exerciseId]
                        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                itemVerticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    meta?.name ?: ex.exerciseId,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = if (meta != null) Modifier.clickable { onInspectExercise(meta) } else Modifier,
                                )
                                if (pr != null) {
                                    Text(
                                        formatPrBadgeLabel(pr, unit),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = gold,
                                    )
                                }
                            }
                            LoggedSetChipsRow(sets = ex.sets, unit = unit)
                        }
                    }
                }
            } else if (workout != null) {
                if (workout.exercises.isEmpty()) {
                    Text("No exercises yet — add them in Plan.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    ExercisePreviewList(
                        exercises = workout.exercises,
                        onInspectExercise = onInspectExercise,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveWorkoutView(
    active: ActiveWorkout,
    unit: String,
    onUpdateActive: (ActiveWorkout) -> Unit,
    onFinish: (ActiveWorkout) -> Unit,
    onDiscard: () -> Unit,
    onOpenWeightPicker: (title: String, currentKg: Double, onSelect: (Double) -> Unit) -> Unit,
) {
    val haptics = LocalHapticFeedback.current

    // Timer is hidden by default and only shown when tapped.
    var timerVisible by remember(active.startedAt) { mutableStateOf(false) }
    var elapsedSec by remember(active.startedAt) {
        mutableLongStateOf(((System.currentTimeMillis() - active.startedAt) / 1000L).coerceAtLeast(0L))
    }
    LaunchedEffect(active.startedAt, timerVisible) {
        if (!timerVisible) return@LaunchedEffect
        while (true) {
            elapsedSec = ((System.currentTimeMillis() - active.startedAt) / 1000L).coerceAtLeast(0L)
            delay(1_000L)
        }
    }

    val totalEx = active.exercises.size
    val idx = active.currentIndex.coerceIn(0, (totalEx - 1).coerceAtLeast(0))

    fun nextUndoneExcluding(current: Int): Int? {
        for (i in (current + 1) until active.exercises.size) if (!active.exercises[i].done) return i
        for (i in 0 until current) if (!active.exercises[i].done) return i
        return null
    }
    val isFinalStep = nextUndoneExcluding(idx) == null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Compact top bar: workout name + hidden-by-default tap-to-reveal timer + quiet controls.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    painterResource(R.drawable.ic_lock),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    active.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (timerVisible) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.clickable {
                        timerVisible = !timerVisible
                        if (timerVisible) {
                            elapsedSec = ((System.currentTimeMillis() - active.startedAt) / 1000L).coerceAtLeast(0L)
                        }
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = if (timerVisible) 10.dp else 8.dp,
                            vertical = 5.dp,
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_clock),
                            contentDescription = if (timerVisible) "Hide workout timer" else "Show workout timer",
                            tint = if (timerVisible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                        if (timerVisible) {
                            Text(
                                formatDuration(elapsedSec),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                if (active.completedSets > 0 && !isFinalStep) {
                    TextButton(
                        onClick = { onFinish(active) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text("Finish", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }

                TextButton(
                    onClick = onDiscard,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                ) {
                    Text("Discard", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        ExerciseStage(
            exercises = active.exercises.map { StageExerciseItem(exerciseId = it.exerciseId, done = it.done) },
            currentIndex = idx,
            unit = unit,
            isEditMode = false,
            doneCount = active.completedExercises,
            setsForIndex = { i ->
                active.exercises[i].sets.map { s ->
                    StageSetItem(weightKg = s.weightKg, reps = s.reps, skipped = s.skipped, deletable = s.extra)
                }
            },
            onSelectIndex = { next -> onUpdateActive(active.copy(currentIndex = next)) },
            onAddSet = { targetIdx ->
                val updated = active.exercises.mapIndexed { i, e ->
                    if (i != targetIdx || e.sets.size >= MAX_SETS_PER_EXERCISE) e else {
                        val last = e.sets.lastOrNull() ?: ActiveSet(0.0, 10, skipped = false)
                        e.copy(sets = e.sets + ActiveSet(last.weightKg, last.reps, skipped = false, extra = true))
                    }
                }
                onUpdateActive(active.copy(exercises = updated))
            },
            onChangeWeight = { targetIdx, setIdx, newKg ->
                val updated = active.exercises.mapIndexed { i, e ->
                    if (i != targetIdx) e else e.copy(
                        sets = e.sets.mapIndexed { j, s -> if (j != setIdx) s else s.copy(weightKg = newKg) },
                    )
                }
                onUpdateActive(active.copy(exercises = updated))
            },
            onChangeReps = { targetIdx, setIdx, newReps ->
                val updated = active.exercises.mapIndexed { i, e ->
                    if (i != targetIdx) e else e.copy(
                        sets = e.sets.mapIndexed { j, s -> if (j != setIdx) s else s.copy(reps = newReps) },
                    )
                }
                onUpdateActive(active.copy(exercises = updated))
            },
            onToggleSkip = { targetIdx, setIdx ->
                val updated = active.exercises.mapIndexed { i, e ->
                    if (i != targetIdx) e else e.copy(
                        sets = e.sets.mapIndexed { j, s -> if (j != setIdx) s else s.copy(skipped = !s.skipped) },
                    )
                }
                onUpdateActive(active.copy(exercises = updated))
            },
            onDeleteSet = { targetIdx, setIdx ->
                val updated = active.exercises.mapIndexed { i, e ->
                    if (i != targetIdx) e else e.copy(
                        sets = e.sets.filterIndexed { j, _ -> j != setIdx },
                    )
                }
                onUpdateActive(active.copy(exercises = updated))
            },
            onOpenWeightPicker = onOpenWeightPicker,
            footer = { targetIdx, activeSetCount ->
                val isTargetFinal = nextUndoneExcluding(targetIdx) == null
                val completeLabel = if (isTargetFinal) "Finish workout" else "Complete exercise"
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        shadowElevation = 4.dp,
                        modifier = Modifier.size(64.dp).clickable(role = Role.Button) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            val updated = active.copy(
                                exercises = active.exercises.mapIndexed { i, e -> if (i == targetIdx) e.copy(done = true) else e },
                            )
                            val nextIdx = updated.nextUndoneIndex(targetIdx)
                            if (nextIdx != null) {
                                onUpdateActive(updated.copy(currentIndex = nextIdx))
                            } else {
                                onUpdateActive(updated)
                                onFinish(updated)
                            }
                        },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painterResource(R.drawable.ic_check),
                                contentDescription = completeLabel,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                    if (isTargetFinal) {
                        Text(
                            "Finish workout",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (activeSetCount == 0) {
                        Text(
                            "All sets skipped — this exercise will not be logged",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
        )
    }
}
