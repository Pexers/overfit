package com.pexers.overfit.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pexers.overfit.R
import com.pexers.overfit.core.ActiveSet
import com.pexers.overfit.core.ActiveWorkout
import com.pexers.overfit.core.DAYS
import com.pexers.overfit.core.Exercise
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
    val dark = LocalOverfitDarkTheme.current
    val gold = if (dark) OverfitGoldDark else OverfitGoldLight
    val haptics = LocalHapticFeedback.current

    // Timer is hidden by default and only shown when tapped.
    var timerVisible by remember(active.startedAt) { mutableStateOf(false) }
    var zoomedFrame by remember { mutableStateOf<Pair<String, String>?>(null) }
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
    val doneCount = active.completedExercises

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

        // Segmented step progress bar + exercise stepper arrows.
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (i in 0 until totalEx) {
                    val item = active.exercises[i]
                    val segColor = when {
                        item.done -> MaterialTheme.colorScheme.primary
                        i == idx -> gold
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(segColor)
                            .clickable { onUpdateActive(active.copy(currentIndex = i)) },
                    )
                }
            }

            if (totalEx > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { onUpdateActive(active.copy(currentIndex = (idx - 1).coerceAtLeast(0))) },
                        enabled = idx > 0,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_left), contentDescription = "Previous exercise", modifier = Modifier.size(20.dp))
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            "Exercise ${idx + 1} of $totalEx",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val currentEx = active.exercises[idx]
                        if (currentEx.done) {
                            Surface(shape = RoundedCornerShape(999.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                Text(
                                    "Done",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                                )
                            }
                        } else if (doneCount > 0) {
                            Text(
                                "· $doneCount done",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    IconButton(
                        onClick = { onUpdateActive(active.copy(currentIndex = (idx + 1).coerceAtMost(totalEx - 1))) },
                        enabled = idx < totalEx - 1,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_right), contentDescription = "Next exercise", modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        // Borderless full-height focused exercise stage — swipe horizontally to switch exercises.
        AnimatedContent(
            targetState = idx,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(active, idx, totalEx) {
                    if (totalEx <= 1) return@pointerInput
                    var dragTotal = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dragTotal = 0f },
                        onDragCancel = { dragTotal = 0f },
                        onHorizontalDrag = { _, dragAmount -> dragTotal += dragAmount },
                        onDragEnd = {
                            val thresholdPx = 56.dp.toPx()
                            if (dragTotal <= -thresholdPx && idx < totalEx - 1) {
                                onUpdateActive(active.copy(currentIndex = idx + 1))
                            } else if (dragTotal >= thresholdPx && idx > 0) {
                                onUpdateActive(active.copy(currentIndex = idx - 1))
                            }
                            dragTotal = 0f
                        },
                    )
                },
            transitionSpec = {
                if (targetState >= initialState) {
                    (slideInHorizontally { it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut())
                } else {
                    (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { it / 4 } + fadeOut())
                }
            },
            label = "ActiveExerciseTransition",
        ) { targetIdx ->
            val ex = active.exercises[targetIdx]
            val meta = exerciseById(ex.exerciseId)
            val activeSetCount = ex.sets.count { !it.skipped }
            val isTargetFinal = nextUndoneExcluding(targetIdx) == null
            val completeLabel = if (isTargetFinal) "Finish workout" else "Complete exercise"

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Exercise title & taxonomy (category pill + plain unboxed equipment text)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        meta?.name ?: ex.exerciseId,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    if (meta != null) {
                        ExerciseTaxonomyRow(exercise = meta, centered = true)
                    }
                }

                // Both movement frames shown side by side — tapping zooms that single frame.
                if (meta != null && meta.frames.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        for ((fIdx, frame) in meta.frames.withIndex()) {
                            Column(
                                modifier = Modifier.weight(1f).clickable {
                                    zoomedFrame = frame.file to "${fIdx + 1}. ${frame.label}"
                                },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                ExerciseAssetImage(
                                    file = frame.file,
                                    contentDescription = "${meta.name} — ${frame.label}",
                                    fullSize = true,
                                    modifier = Modifier
                                        .heightIn(max = 152.dp)
                                        .aspectRatio(1f),
                                )
                                Text(
                                    "${fIdx + 1}. ${frame.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Flat hairline-separated sets list; takes remaining height without page scrolling
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "SETS",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                if (activeSetCount < ex.sets.size) "$activeSetCount of ${ex.sets.size} active"
                                else plural(ex.sets.size, "set"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            onClick = {
                                val last = ex.sets.lastOrNull() ?: ActiveSet(0.0, 10, skipped = false)
                                val updated = active.exercises.mapIndexed { i, e ->
                                    if (i != targetIdx) e else e.copy(
                                        sets = e.sets + ActiveSet(last.weightKg, last.reps, skipped = false, extra = true),
                                    )
                                }
                                onUpdateActive(active.copy(exercises = updated))
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Icon(painterResource(R.drawable.ic_plus), contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Add set", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                    ) {
                        for ((setIdx, set) in ex.sets.withIndex()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            val rowAlpha = if (set.skipped) 0.45f else 1f
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .alpha(rowAlpha),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "${setIdx + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                if (meta?.weighted == false) {
                                    Text(
                                        text = "Bodyweight",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textDecoration = if (set.skipped) TextDecoration.LineThrough else TextDecoration.None,
                                        modifier = Modifier.alpha(rowAlpha),
                                    )
                                } else {
                                    WeightChip(
                                        weightKg = set.weightKg,
                                        unit = unit,
                                        modifier = Modifier.alpha(rowAlpha),
                                        onClick = if (set.skipped) null else {
                                            {
                                                onOpenWeightPicker("${meta?.name ?: ex.exerciseId} — Set ${setIdx + 1}", set.weightKg) { newKg ->
                                                    val updated = active.exercises.mapIndexed { i, e ->
                                                        if (i != targetIdx) e else e.copy(
                                                            sets = e.sets.mapIndexed { j, s -> if (j != setIdx) s else s.copy(weightKg = newKg) },
                                                        )
                                                    }
                                                    onUpdateActive(active.copy(exercises = updated))
                                                }
                                            }
                                        },
                                    )
                                }

                                // Compact borderless reps stepper with comfortable >=40dp touch targets
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.alpha(rowAlpha),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(width = 36.dp, height = 36.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable(enabled = !set.skipped && set.reps > 1, role = Role.Button) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    val updated = active.exercises.mapIndexed { i, e ->
                                                        if (i != targetIdx) e else e.copy(
                                                            sets = e.sets.mapIndexed { j, s ->
                                                                if (j != setIdx) s else s.copy(reps = (s.reps - 1).coerceAtLeast(1))
                                                            },
                                                        )
                                                    }
                                                    onUpdateActive(active.copy(exercises = updated))
                                                },
                                        ) {
                                            Text(
                                                "−",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                        Text(
                                            "${set.reps}r",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            textDecoration = if (set.skipped) TextDecoration.LineThrough else TextDecoration.None,
                                            modifier = Modifier.padding(horizontal = 4.dp),
                                        )
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(width = 36.dp, height = 36.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable(enabled = !set.skipped && set.reps < 200, role = Role.Button) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    val updated = active.exercises.mapIndexed { i, e ->
                                                        if (i != targetIdx) e else e.copy(
                                                            sets = e.sets.mapIndexed { j, s ->
                                                                if (j != setIdx) s else s.copy(reps = (s.reps + 1).coerceAtMost(200))
                                                            },
                                                        )
                                                    }
                                                    onUpdateActive(active.copy(exercises = updated))
                                                },
                                        ) {
                                            Text(
                                                "+",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }

                                Spacer(Modifier.weight(1f))

                                // Skip / Undo button (planned sets can only be skipped; added extra sets can also be deleted)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (set.skipped) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clickable(role = Role.Button) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                val updated = active.exercises.mapIndexed { i, e ->
                                                    if (i != targetIdx) e else e.copy(
                                                        sets = e.sets.mapIndexed { j, s -> if (j != setIdx) s else s.copy(skipped = !s.skipped) },
                                                    )
                                                }
                                                onUpdateActive(active.copy(exercises = updated))
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                painterResource(if (set.skipped) R.drawable.ic_undo else R.drawable.ic_skip),
                                                contentDescription = if (set.skipped) "Undo skip set ${setIdx + 1}" else "Skip set ${setIdx + 1}",
                                                tint = if (set.skipped) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Text(
                                                if (set.skipped) "Undo" else "Skip",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (set.skipped) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }

                                    if (set.extra) {
                                        IconButton(
                                            onClick = {
                                                val updated = active.exercises.mapIndexed { i, e ->
                                                    if (i != targetIdx) e else e.copy(
                                                        sets = e.sets.filterIndexed { j, _ -> j != setIdx },
                                                    )
                                                }
                                                onUpdateActive(active.copy(exercises = updated))
                                            },
                                            modifier = Modifier.size(40.dp),
                                        ) {
                                            Icon(
                                                painterResource(R.drawable.ic_delete),
                                                contentDescription = "Delete added set ${setIdx + 1}",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Big, central whole-exercise checkmark pinned cleanly at the bottom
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
            }
        }
    }

    zoomedFrame?.let { (file, caption) ->
        ImageZoomDialog(
            file = file,
            caption = caption,
            onDismiss = { zoomedFrame = null },
        )
    }
}
