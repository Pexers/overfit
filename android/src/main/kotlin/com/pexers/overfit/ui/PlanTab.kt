package com.pexers.overfit.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.pexers.overfit.R
import com.pexers.overfit.core.DAYS
import com.pexers.overfit.core.Exercise
import com.pexers.overfit.core.MAX_EXERCISES_PER_WORKOUT
import com.pexers.overfit.core.MAX_SETS_PER_EXERCISE
import com.pexers.overfit.core.PLAN_SORT_OPTIONS
import com.pexers.overfit.core.Plan
import com.pexers.overfit.core.PlannedSet
import com.pexers.overfit.core.SORT_NEWEST
import com.pexers.overfit.core.WorkoutTemplate
import com.pexers.overfit.core.exerciseById
import com.pexers.overfit.core.formatPlannedSetsSummary

data class WorkoutEditDraft(
    val workout: WorkoutTemplate,
    val assignedDays: Set<String>,
    val originalWorkout: WorkoutTemplate?,
    val originalDays: Set<String>,
    val initialName: String = workout.name,
    val editingExerciseIndex: Int? = null,
) {
    val isNew: Boolean get() = originalWorkout == null
    val hasChanges: Boolean
        get() = if (isNew) {
            workout.exercises.isNotEmpty() || assignedDays.isNotEmpty() || workout.name.trim() != initialName
        } else {
            workout != originalWorkout || assignedDays != originalDays
        }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanTab(
    plan: Plan,
    onStartCreateWorkout: () -> Unit,
    onStartEditWorkout: (WorkoutTemplate) -> Unit,
    onInspectExercise: (Exercise) -> Unit,
) {
    var sortBy by rememberSaveable { mutableStateOf(SORT_NEWEST) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    val sortedSaved = remember(plan, sortBy) { plan.sortedWorkouts(sortBy) }
    val count = plan.workouts.size
    val sortLabel = PLAN_SORT_OPTIONS.firstOrNull { it.first == sortBy }?.second ?: "Newest"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Workouts", style = MaterialTheme.typography.headlineSmall)
                Text(
                    if (count == 0) "Build reusable workouts and assign them to days of the week."
                    else "${plural(count, "saved workout")} · assign each to any days of the week",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.size(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (count > 1) {
                    Box {
                        OutlinedButton(
                            onClick = { sortMenuOpen = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Text(sortLabel, style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.size(4.dp))
                            Icon(painterResource(R.drawable.ic_down), contentDescription = "Sort workouts", modifier = Modifier.size(14.dp))
                        }
                        DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                            for ((id, label) in PLAN_SORT_OPTIONS) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = label,
                                            fontWeight = if (id == sortBy) FontWeight.Bold else FontWeight.Normal,
                                            color = if (id == sortBy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        )
                                    },
                                    onClick = {
                                        sortBy = id
                                        sortMenuOpen = false
                                    },
                                )
                            }
                        }
                    }
                }
                Button(onClick = onStartCreateWorkout) {
                    Icon(painterResource(R.drawable.ic_plus), contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("New")
                }
            }
        }

        if (sortedSaved.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_dumbbell), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("No saved workouts yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Create your first workout and assign it to any days of the week.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            for (wk in sortedSaved) {
                val assignedDays = plan.daysForWorkout(wk.id).toSet()
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                wk.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.size(8.dp))
                            OutlinedButton(
                                onClick = { onStartEditWorkout(wk) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Icon(painterResource(R.drawable.ic_edit), contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Edit")
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (assignedDays.isEmpty()) {
                                Text(
                                    "Unscheduled",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                for (d in DAYS) {
                                    if (d.id !in assignedDays) continue
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.primary,
                                    ) {
                                        Text(
                                            text = d.shortLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                "· ${workoutSummaryLine(wk.exercises)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (wk.exercises.isNotEmpty()) {
                            ExercisePreviewList(
                                exercises = wk.exercises,
                                onInspectExercise = onInspectExercise,
                                onMore = { onStartEditWorkout(wk) },
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
    }
}

/**
 * Full-screen distraction-free workout editor (no top/bottom chrome) that reuses [ExerciseStage]
 * for per-set weight & rep editing without nested boxes or the training completion checkmark.
 */
@Composable
fun WorkoutEditorScreen(
    draft: WorkoutEditDraft,
    unit: String,
    onUpdateDraft: (WorkoutEditDraft) -> Unit,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
    onDeleteWorkout: () -> Unit,
    onOpenExercisePicker: () -> Unit,
    onOpenWeightPicker: (title: String, currentKg: Double, onSelect: (Double) -> Unit) -> Unit,
) {
    val workout = draft.workout
    val exercises = workout.exercises
    val hasExercises = exercises.isNotEmpty()
    val stageIdx = draft.editingExerciseIndex?.takeIf { hasExercises }?.coerceIn(0, exercises.lastIndex)

    fun mutateSets(exerciseIdx: Int, updater: (List<PlannedSet>) -> List<PlannedSet>) {
        val nextExercises = exercises.mapIndexed { i, ex ->
            if (i != exerciseIdx) ex else {
                val updated = updater(ex.sets).take(MAX_SETS_PER_EXERCISE)
                ex.copy(sets = updated.ifEmpty { listOf(PlannedSet(0.0, 10)) })
            }
        }
        onUpdateDraft(draft.copy(workout = workout.copy(exercises = nextExercises)))
    }

    fun removeExerciseAt(exerciseIdx: Int) {
        if (exerciseIdx !in exercises.indices) return
        val nextExercises = exercises.filterIndexed { i, _ -> i != exerciseIdx }
        val nextStageIdx = when {
            stageIdx == null -> null
            nextExercises.isEmpty() -> null
            else -> stageIdx.coerceAtMost(nextExercises.lastIndex)
        }
        onUpdateDraft(
            draft.copy(
                workout = workout.copy(exercises = nextExercises),
                editingExerciseIndex = nextStageIdx,
            ),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (stageIdx != null) {
            // Exercise stage top bar: Back to workout + inline editable name on left, Add + Save on right.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = { onUpdateDraft(draft.copy(editingExerciseIndex = null)) },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_left),
                            contentDescription = "Back to workout",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    val nameFieldState = rememberTextFieldState(workout.name)
                    val latestDraft by rememberUpdatedState(draft)
                    val latestOnUpdate by rememberUpdatedState(onUpdateDraft)
                    LaunchedEffect(workout.id) {
                        snapshotFlow { nameFieldState.text.toString() }.collect { typed ->
                            if (typed != latestDraft.workout.name) {
                                latestOnUpdate(latestDraft.copy(workout = latestDraft.workout.copy(name = typed)))
                            }
                        }
                    }
                    LaunchedEffect(workout.name) {
                        if (nameFieldState.text.toString() != workout.name) {
                            nameFieldState.setTextAndPlaceCursorAtEnd(workout.name)
                        }
                    }
                    BasicTextField(
                        state = nameFieldState,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        inputTransformation = InputTransformation.maxLengthReject(60),
                        textStyle = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .widthIn(min = 96.dp, max = 240.dp),
                        decorator = { inner ->
                            Box(modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
                                if (nameFieldState.text.isEmpty()) {
                                    Text(
                                        "Workout name",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                inner()
                            }
                        },
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = onOpenExercisePicker,
                        enabled = exercises.size < MAX_EXERCISES_PER_WORKOUT,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_plus),
                            contentDescription = "Add exercise",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Button(
                        onClick = onSave,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.size(5.dp))
                        Text("Save", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            ExerciseStage(
                exercises = exercises.map { StageExerciseItem(exerciseId = it.exerciseId, done = false) },
                currentIndex = stageIdx,
                unit = unit,
                isEditMode = true,
                setsForIndex = { i ->
                    val list = exercises[i].sets
                    val canDelete = list.size > 1
                    list.map { s ->
                        StageSetItem(weightKg = s.weightKg, reps = s.reps, skipped = false, deletable = canDelete)
                    }
                },
                onSelectIndex = { next -> onUpdateDraft(draft.copy(editingExerciseIndex = next)) },
                onAddSet = { targetIdx ->
                    mutateSets(targetIdx) { list ->
                        if (list.size >= MAX_SETS_PER_EXERCISE) list else {
                            val last = list.lastOrNull() ?: PlannedSet(0.0, 10)
                            list + PlannedSet(weightKg = last.weightKg, reps = last.reps)
                        }
                    }
                },
                onChangeWeight = { targetIdx, setIdx, newKg ->
                    mutateSets(targetIdx) { list ->
                        list.mapIndexed { j, s -> if (j != setIdx) s else s.copy(weightKg = newKg) }
                    }
                },
                onChangeReps = { targetIdx, setIdx, newReps ->
                    mutateSets(targetIdx) { list ->
                        list.mapIndexed { j, s -> if (j != setIdx) s else s.copy(reps = newReps) }
                    }
                },
                onDeleteSet = { targetIdx, setIdx ->
                    mutateSets(targetIdx) { list ->
                        if (list.size <= 1) list else list.filterIndexed { j, _ -> j != setIdx }
                    }
                },
                onRemoveExercise = { targetIdx -> removeExerciseAt(targetIdx) },
                onOpenWeightPicker = onOpenWeightPicker,
                footer = null, // No finish checkmark in edit mode.
            )
        } else {
            // Overview top bar: Discard on left, Save on right (well-distributed, zero clutter).
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDiscard,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                ) {
                    Text("Discard", style = MaterialTheme.typography.labelMedium)
                }
                Button(
                    onClick = onSave,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.size(5.dp))
                    Text("Save", style = MaterialTheme.typography.labelMedium)
                }
            }

            // Flat, borderless workout overview: name, weekday assignment, drag-to-reorder exercise list (tap any to edit sets), delete.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                OutlinedTextField(
                    value = workout.name,
                    onValueChange = { name ->
                        if (name.length <= 60) {
                            onUpdateDraft(draft.copy(workout = workout.copy(name = name)))
                        }
                    },
                    singleLine = true,
                    label = { Text("Workout name") },
                    modifier = Modifier.fillMaxWidth(),
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "WEEKLY SCHEDULE",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        for (d in DAYS) {
                            val on = d.id in draft.assignedDays
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        val next = if (on) draft.assignedDays - d.id else draft.assignedDays + d.id
                                        onUpdateDraft(draft.copy(assignedDays = next))
                                    },
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                ) {
                                    Text(
                                        text = d.shortLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "EXERCISES",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                workoutSummaryLine(exercises),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (hasExercises) {
                            TextButton(
                                onClick = onOpenExercisePicker,
                                enabled = exercises.size < MAX_EXERCISES_PER_WORKOUT,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Icon(painterResource(R.drawable.ic_plus), contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Add exercise", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    if (exercises.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_dumbbell),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text("No exercises yet", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Add exercises and customize weights and reps for every set.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(onClick = onOpenExercisePicker) {
                                    Icon(painterResource(R.drawable.ic_plus), contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Add exercise")
                                }
                            }
                        }
                    } else {
                        var draggedId by remember(workout.id) { mutableStateOf<String?>(null) }
                        var dragOffsetY by remember(workout.id) { mutableFloatStateOf(0f) }
                        var dragList by remember(workout.id) { mutableStateOf(exercises) }
                        val itemHeights = remember(workout.id) { mutableStateMapOf<String, Int>() }
                        val currentExercises by rememberUpdatedState(exercises)
                        val currentDraft by rememberUpdatedState(draft)
                        val currentOnUpdate by rememberUpdatedState(onUpdateDraft)
                        val displayedExercises = if (draggedId != null) dragList else exercises
                        val canDrag = displayedExercises.size > 1

                        Column {
                            for ((rowIdx, item) in displayedExercises.withIndex()) {
                                key(item.id) {
                                    val meta = exerciseById(item.exerciseId)
                                    val exName = meta?.name ?: item.exerciseId
                                    val isDragging = draggedId == item.id
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .zIndex(if (isDragging) 1f else 0f)
                                            .onGloballyPositioned { itemHeights[item.id] = it.size.height }
                                            .graphicsLayer { translationY = if (isDragging) dragOffsetY else 0f }
                                            .then(
                                                if (isDragging) {
                                                    Modifier
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                    ) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .width(30.dp)
                                                    .height(44.dp)
                                                    .pointerInput(item.id, workout.id, canDrag) {
                                                        if (!canDrag) return@pointerInput
                                                        detectVerticalDragGestures(
                                                            onDragStart = {
                                                                dragList = currentExercises
                                                                draggedId = item.id
                                                                dragOffsetY = 0f
                                                            },
                                                            onVerticalDrag = { change, dragAmount ->
                                                                change.consume()
                                                                dragOffsetY += dragAmount
                                                                var idx = dragList.indexOfFirst { it.id == item.id }
                                                                if (idx == -1) return@detectVerticalDragGestures
                                                                while (dragOffsetY > 0f && idx < dragList.lastIndex) {
                                                                    val next = dragList[idx + 1]
                                                                    val step = itemHeights[next.id]?.toFloat() ?: 0f
                                                                    if (step > 0f && dragOffsetY > step / 2f) {
                                                                        val updated = dragList.toMutableList()
                                                                        val moved = updated.removeAt(idx)
                                                                        updated.add(idx + 1, moved)
                                                                        dragList = updated
                                                                        dragOffsetY -= step
                                                                        idx += 1
                                                                    } else {
                                                                        break
                                                                    }
                                                                }
                                                                while (dragOffsetY < 0f && idx > 0) {
                                                                    val prev = dragList[idx - 1]
                                                                    val step = itemHeights[prev.id]?.toFloat() ?: 0f
                                                                    if (step > 0f && dragOffsetY < -step / 2f) {
                                                                        val updated = dragList.toMutableList()
                                                                        val moved = updated.removeAt(idx)
                                                                        updated.add(idx - 1, moved)
                                                                        dragList = updated
                                                                        dragOffsetY += step
                                                                        idx -= 1
                                                                    } else {
                                                                        break
                                                                    }
                                                                }
                                                            },
                                                            onDragEnd = {
                                                                val finalOrder = dragList
                                                                draggedId = null
                                                                dragOffsetY = 0f
                                                                if (finalOrder.map { it.id } != currentExercises.map { it.id }) {
                                                                    currentOnUpdate(
                                                                        currentDraft.copy(
                                                                            workout = currentDraft.workout.copy(exercises = finalOrder),
                                                                        ),
                                                                    )
                                                                }
                                                            },
                                                            onDragCancel = {
                                                                draggedId = null
                                                                dragOffsetY = 0f
                                                            },
                                                        )
                                                    },
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_drag_handle),
                                                    contentDescription = "Drag to reorder",
                                                    tint = if (canDrag) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outlineVariant,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }

                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        onUpdateDraft(draft.copy(editingExerciseIndex = rowIdx))
                                                    }
                                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(24.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        "${rowIdx + 1}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                Text(
                                                    exName,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Text(
                                                    formatPlannedSetsSummary(item.sets),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.secondary,
                                                )
                                                Icon(
                                                    painterResource(R.drawable.ic_right),
                                                    contentDescription = "Edit sets",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }

                                            IconButton(
                                                onClick = { removeExerciseAt(rowIdx) },
                                                modifier = Modifier.size(40.dp),
                                            ) {
                                                Icon(
                                                    painterResource(R.drawable.ic_delete),
                                                    contentDescription = "Remove $exName",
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
                }

                if (!draft.isNew) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(modifier = Modifier.fillMaxWidth()) {
                        TextButton(
                            onClick = onDeleteWorkout,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        ) {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Delete workout")
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
