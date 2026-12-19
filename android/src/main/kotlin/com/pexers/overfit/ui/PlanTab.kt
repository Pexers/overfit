package com.pexers.overfit.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.pexers.overfit.R
import com.pexers.overfit.core.DAYS
import com.pexers.overfit.core.Exercise
import com.pexers.overfit.core.PLAN_SORT_OPTIONS
import com.pexers.overfit.core.Plan
import com.pexers.overfit.core.PlannedExercise
import com.pexers.overfit.core.SORT_NEWEST
import com.pexers.overfit.core.WorkoutTemplate
import com.pexers.overfit.core.categoryLabel
import com.pexers.overfit.core.exerciseById

data class WorkoutEditDraft(
    val workout: WorkoutTemplate,
    val assignedDays: Set<String>,
    val originalWorkout: WorkoutTemplate?,
    val originalDays: Set<String>,
    val initialName: String = workout.name,
) {
    val isNew: Boolean get() = originalWorkout == null
    val hasChanges: Boolean
        get() = if (isNew) {
            workout.exercises.isNotEmpty() || assignedDays.isNotEmpty() || workout.name.trim() != initialName
        } else {
            workout != originalWorkout || assignedDays != originalDays
        }
}

@Composable
fun PlanTab(
    plan: Plan,
    editDraft: WorkoutEditDraft?,
    onStartCreateWorkout: () -> Unit,
    onStartEditWorkout: (WorkoutTemplate) -> Unit,
    onUpdateDraft: (WorkoutEditDraft) -> Unit,
    onSaveDraft: () -> Unit,
    onDiscardDraft: () -> Unit,
    onDeleteWorkout: (WorkoutTemplate) -> Unit,
    onOpenExercisePicker: (workoutId: String) -> Unit,
    onInspectExercise: (Exercise) -> Unit,
    onOpenWeightPicker: (title: String, currentKg: Double, onSelect: (Double) -> Unit) -> Unit,
) {
    val unit = plan.settings.unit
    var sortBy by rememberSaveable { mutableStateOf(SORT_NEWEST) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    val newDraft = editDraft?.takeIf { it.isNew }
    val sortedSaved = remember(plan, sortBy) { plan.sortedWorkouts(sortBy) }
    val savedWorkouts = remember(sortedSaved, editDraft) {
        val existingDraft = editDraft?.takeIf { !it.isNew }
        if (existingDraft == null) sortedSaved
        else sortedSaved.map { if (it.id == existingDraft.workout.id) existingDraft.workout else it }
    }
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
                Button(
                    onClick = onStartCreateWorkout,
                    enabled = newDraft == null,
                ) {
                    Icon(painterResource(R.drawable.ic_plus), contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("New")
                }
            }
        }

        if (newDraft != null) {
            WorkoutTemplateCard(
                workout = newDraft.workout,
                assignedDays = newDraft.assignedDays,
                unit = unit,
                editing = true,
                isNewDraft = true,
                onStartEdit = {},
                onSaveEdit = onSaveDraft,
                onDiscardEdit = onDiscardDraft,
                onRename = { name ->
                    onUpdateDraft(newDraft.copy(workout = newDraft.workout.copy(name = name)))
                },
                onToggleDay = { dayId ->
                    val next = if (dayId in newDraft.assignedDays) newDraft.assignedDays - dayId else newDraft.assignedDays + dayId
                    onUpdateDraft(newDraft.copy(assignedDays = next))
                },
                onAddExercise = { onOpenExercisePicker(newDraft.workout.id) },
                onDeleteWorkout = {},
                onUpdateExercise = { updatedEx ->
                    onUpdateDraft(
                        newDraft.copy(
                            workout = newDraft.workout.copy(
                                exercises = newDraft.workout.exercises.map { if (it.id == updatedEx.id) updatedEx else it },
                            ),
                        ),
                    )
                },
                onReorderExercises = { reordered ->
                    onUpdateDraft(newDraft.copy(workout = newDraft.workout.copy(exercises = reordered)))
                },
                onRemoveExercise = { itemId ->
                    onUpdateDraft(
                        newDraft.copy(
                            workout = newDraft.workout.copy(
                                exercises = newDraft.workout.exercises.filterNot { it.id == itemId },
                            ),
                        ),
                    )
                },
                onInspectExercise = onInspectExercise,
                onOpenWeightPicker = onOpenWeightPicker,
            )

            if (savedWorkouts.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "SAVED WORKOUTS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }

        if (savedWorkouts.isEmpty() && newDraft == null) {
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
            for (wk in savedWorkouts) {
                val activeDraft = editDraft?.takeIf { !it.isNew && it.workout.id == wk.id }
                val isEditing = activeDraft != null
                val assignedDays = activeDraft?.assignedDays ?: plan.daysForWorkout(wk.id).toSet()
                WorkoutTemplateCard(
                    workout = wk,
                    assignedDays = assignedDays,
                    unit = unit,
                    editing = isEditing,
                    isNewDraft = false,
                    onStartEdit = { onStartEditWorkout(wk) },
                    onSaveEdit = onSaveDraft,
                    onDiscardEdit = onDiscardDraft,
                    onRename = { name ->
                        activeDraft?.let { d -> onUpdateDraft(d.copy(workout = d.workout.copy(name = name))) }
                    },
                    onToggleDay = { dayId ->
                        activeDraft?.let { d ->
                            val next = if (dayId in d.assignedDays) d.assignedDays - dayId else d.assignedDays + dayId
                            onUpdateDraft(d.copy(assignedDays = next))
                        }
                    },
                    onAddExercise = { onOpenExercisePicker(wk.id) },
                    onDeleteWorkout = { onDeleteWorkout(wk) },
                    onUpdateExercise = { updatedEx ->
                        activeDraft?.let { d ->
                            onUpdateDraft(
                                d.copy(
                                    workout = d.workout.copy(
                                        exercises = d.workout.exercises.map { if (it.id == updatedEx.id) updatedEx else it },
                                    ),
                                ),
                            )
                        }
                    },
                    onReorderExercises = { reordered ->
                        activeDraft?.let { d ->
                            onUpdateDraft(d.copy(workout = d.workout.copy(exercises = reordered)))
                        }
                    },
                    onRemoveExercise = { itemId ->
                        activeDraft?.let { d ->
                            onUpdateDraft(
                                d.copy(
                                    workout = d.workout.copy(
                                        exercises = d.workout.exercises.filterNot { it.id == itemId },
                                    ),
                                ),
                            )
                        }
                    },
                    onInspectExercise = onInspectExercise,
                    onOpenWeightPicker = onOpenWeightPicker,
                )
            }
        }

        Spacer(Modifier.height(20.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkoutTemplateCard(
    workout: WorkoutTemplate,
    assignedDays: Set<String>,
    unit: String,
    editing: Boolean,
    isNewDraft: Boolean,
    onStartEdit: () -> Unit,
    onSaveEdit: () -> Unit,
    onDiscardEdit: () -> Unit,
    onRename: (String) -> Unit,
    onToggleDay: (String) -> Unit,
    onAddExercise: () -> Unit,
    onDeleteWorkout: () -> Unit,
    onUpdateExercise: (PlannedExercise) -> Unit,
    onReorderExercises: (List<PlannedExercise>) -> Unit,
    onRemoveExercise: (String) -> Unit,
    onInspectExercise: (Exercise) -> Unit,
    onOpenWeightPicker: (title: String, currentKg: Double, onSelect: (Double) -> Unit) -> Unit,
) {

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            if (editing) 1.5.dp else 1.dp,
            if (editing) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!editing) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        workout.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.size(8.dp))
                    OutlinedButton(
                        onClick = onStartEdit,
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
                        "· ${workoutSummaryLine(workout.exercises)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (workout.exercises.isNotEmpty()) {
                    ExercisePreviewList(
                        exercises = workout.exercises,
                        onInspectExercise = onInspectExercise,
                        onMore = onStartEdit,
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (isNewDraft) "New workout" else "Editing workout",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        TextButton(
                            onClick = onDiscardEdit,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Text("Discard")
                        }
                        Button(
                            onClick = onSaveEdit,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Save")
                        }
                    }
                }

                OutlinedTextField(
                    value = workout.name,
                    onValueChange = onRename,
                    singleLine = true,
                    label = { Text("Workout name") },
                    modifier = Modifier.fillMaxWidth(),
                )

                // Weekday assignment toggles — all 7 days fit on screen without clipping
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (d in DAYS) {
                        val on = d.id in assignedDays
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onToggleDay(d.id) },
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 6.dp),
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

                if (workout.exercises.isEmpty()) {
                    Text(
                        text = "Tap “Add exercise” below to add movements.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    var draggedId by remember(workout.id) { mutableStateOf<String?>(null) }
                    var dragOffsetY by remember(workout.id) { mutableFloatStateOf(0f) }
                    var dragList by remember(workout.id) { mutableStateOf(workout.exercises) }
                    val itemHeights = remember(workout.id) { mutableStateMapOf<String, Int>() }
                    val currentExercises by rememberUpdatedState(workout.exercises)
                    val currentOnReorder by rememberUpdatedState(onReorderExercises)
                    val spacingPx = with(LocalDensity.current) { 8.dp.toPx() }
                    val displayedExercises = if (draggedId != null) dragList else workout.exercises
                    val canDrag = displayedExercises.size > 1

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (item in displayedExercises) {
                            key(item.id) {
                                val meta = exerciseById(item.exerciseId)
                                val isDragging = draggedId == item.id
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isDragging) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.background,
                                    shadowElevation = if (isDragging) 6.dp else 0.dp,
                                    border = BorderStroke(
                                        if (isDragging) 1.5.dp else 1.dp,
                                        if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .zIndex(if (isDragging) 1f else 0f)
                                        .onGloballyPositioned { itemHeights[item.id] = it.size.height }
                                        .graphicsLayer {
                                            translationY = if (isDragging) dragOffsetY else 0f
                                        },
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .width(24.dp)
                                                    .height(88.dp)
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
                                                                    val step = (itemHeights[next.id]?.toFloat() ?: 0f) + spacingPx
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
                                                                    val step = (itemHeights[prev.id]?.toFloat() ?: 0f) + spacingPx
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
                                                                    currentOnReorder(finalOrder)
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

                                            if (meta != null && meta.frames.isNotEmpty()) {
                                                ExerciseAssetImage(
                                                    file = meta.frames.first().file,
                                                    contentDescription = meta.name,
                                                    modifier = Modifier.size(88.dp).clickable { onInspectExercise(meta) },
                                                )
                                            }

                                            Row(
                                                modifier = Modifier.weight(1f),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.Top,
                                            ) {
                                                Text(
                                                    text = meta?.name ?: item.exerciseId,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                if (meta != null) {
                                                    Spacer(Modifier.size(8.dp))
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = MaterialTheme.colorScheme.primaryContainer,
                                                    ) {
                                                        Text(
                                                            text = categoryLabel(meta.category),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            itemVerticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            StepperPill(
                                                label = "Sets",
                                                value = item.sets,
                                                onDec = { onUpdateExercise(item.copy(sets = (item.sets - 1).coerceAtLeast(1))) },
                                                onInc = { onUpdateExercise(item.copy(sets = (item.sets + 1).coerceAtMost(20))) },
                                            )
                                            StepperPill(
                                                label = "Reps",
                                                value = item.reps,
                                                onDec = { onUpdateExercise(item.copy(reps = (item.reps - 1).coerceAtLeast(1))) },
                                                onInc = { onUpdateExercise(item.copy(reps = (item.reps + 1).coerceAtMost(200))) },
                                            )
                                            if (meta?.weighted == false) {
                                                Text(
                                                    text = "Bodyweight",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            } else {
                                                WeightChip(
                                                    weightKg = item.weightKg,
                                                    unit = unit,
                                                    onClick = {
                                                        onOpenWeightPicker(
                                                            "${meta?.name ?: item.exerciseId} — Target weight",
                                                            item.weightKg,
                                                        ) { newKg -> onUpdateExercise(item.copy(weightKg = newKg)) }
                                                    },
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            if (meta != null && meta.equipment.isNotEmpty()) {
                                                Text(
                                                    text = meta.equipment,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.weight(1f),
                                                )
                                            } else {
                                                Spacer(Modifier.weight(1f))
                                            }
                                            IconButton(onClick = { onRemoveExercise(item.id) }, modifier = Modifier.size(48.dp)) {
                                                Icon(
                                                    painterResource(R.drawable.ic_delete),
                                                    contentDescription = "Remove",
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

                OutlinedButton(onClick = onAddExercise, modifier = Modifier.fillMaxWidth()) {
                    Icon(painterResource(R.drawable.ic_plus), contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Add exercise")
                }

                if (!isNewDraft) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = onDeleteWorkout,
                            colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_delete),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.size(6.dp))
                            Text("Delete workout")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepperPill(
    label: String,
    value: Int,
    onDec: () -> Unit,
    onInc: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 36.dp, height = 36.dp)
                    .clickable(onClick = onDec),
            ) {
                Text(
                    text = "−",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text("$value", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 36.dp, height = 36.dp)
                    .clickable(onClick = onInc),
            ) {
                Text(
                    text = "+",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
