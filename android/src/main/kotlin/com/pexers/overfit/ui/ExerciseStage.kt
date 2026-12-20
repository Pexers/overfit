package com.pexers.overfit.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pexers.overfit.R
import com.pexers.overfit.core.MAX_REPS
import com.pexers.overfit.core.MAX_SETS_PER_EXERCISE
import com.pexers.overfit.core.exerciseById
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

data class StageSetItem(
    val weightKg: Double,
    val reps: Int,
    val skipped: Boolean = false,
    val deletable: Boolean = false,
)

data class StageExerciseItem(
    val exerciseId: String,
    val done: Boolean = false,
)

/**
 * Unified borderless full-height exercise stage shared by Active Training and Workout Editing.
 * Avoids nested cards/boxes, supports segmented progress tapping, prev/next stepping, horizontal
 * swipe transitions, 2-frame movement zoom, and per-set weight/reps editing.
 */
@Composable
fun ColumnScope.ExerciseStage(
    exercises: List<StageExerciseItem>,
    currentIndex: Int,
    unit: String,
    isEditMode: Boolean,
    setsForIndex: (Int) -> List<StageSetItem>,
    onSelectIndex: (Int) -> Unit,
    onAddSet: (exerciseIdx: Int) -> Unit,
    onChangeWeight: (exerciseIdx: Int, setIdx: Int, newKg: Double) -> Unit,
    onChangeReps: (exerciseIdx: Int, setIdx: Int, newReps: Int) -> Unit,
    onToggleSkip: ((exerciseIdx: Int, setIdx: Int) -> Unit)? = null,
    onDeleteSet: ((exerciseIdx: Int, setIdx: Int) -> Unit)? = null,
    onRemoveExercise: ((exerciseIdx: Int) -> Unit)? = null,
    onOpenWeightPicker: (title: String, currentKg: Double, onSelect: (Double) -> Unit) -> Unit,
    doneCount: Int = 0,
    footer: (@Composable (targetIdx: Int, activeSetCount: Int) -> Unit)? = null,
) {
    if (exercises.isEmpty()) return
    val dark = LocalOverfitDarkTheme.current
    val gold = if (dark) OverfitGoldDark else OverfitGoldLight
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var zoomedFrame by remember { mutableStateOf<Pair<String, String>?>(null) }

    val totalEx = exercises.size
    val idx = currentIndex.coerceIn(0, (totalEx - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = idx, pageCount = { totalEx })
    val latestIdx by rememberUpdatedState(idx)
    val latestOnSelect by rememberUpdatedState(onSelectIndex)
    var prevTotalEx by remember { mutableStateOf(totalEx) }

    LaunchedEffect(idx, totalEx) {
        val target = idx.coerceIn(0, (totalEx - 1).coerceAtLeast(0))
        val countChanged = totalEx != prevTotalEx
        prevTotalEx = totalEx
        if (pagerState.currentPage != target) {
            if (countChanged) {
                pagerState.scrollToPage(target)
            } else if (!pagerState.isScrollInProgress) {
                pagerState.animateScrollToPage(target)
            }
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                if (page != latestIdx && page in 0 until pagerState.pageCount) {
                    latestOnSelect(page)
                }
            }
    }

    fun jumpToPage(target: Int) {
        val clamped = target.coerceIn(0, (totalEx - 1).coerceAtLeast(0))
        onSelectIndex(clamped)
        if (pagerState.currentPage != clamped) {
            scope.launch { pagerState.animateScrollToPage(clamped) }
        }
    }

    val activePage = pagerState.currentPage.coerceIn(0, (totalEx - 1).coerceAtLeast(0))

    // Segmented step progress bar + exercise stepper arrows.
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (i in 0 until totalEx) {
                val item = exercises[i]
                val segColor = when {
                    item.done -> MaterialTheme.colorScheme.primary
                    i == activePage -> gold
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(segColor)
                        .clickable { jumpToPage(i) },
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
                    onClick = { jumpToPage(activePage - 1) },
                    enabled = activePage > 0,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_left), contentDescription = "Previous exercise", modifier = Modifier.size(20.dp))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "Exercise ${activePage + 1} of $totalEx",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!isEditMode) {
                        val currentEx = exercises[activePage]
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
                }

                IconButton(
                    onClick = { jumpToPage(activePage + 1) },
                    enabled = activePage < totalEx - 1,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_right), contentDescription = "Next exercise", modifier = Modifier.size(20.dp))
                }
            }
        }
    }

    // Native HorizontalPager: standard live finger-tracking swipe with responsive flick/positional snap.
    HorizontalPager(
        state = pagerState,
        key = { page -> "${page}_${exercises.getOrNull(page)?.exerciseId.orEmpty()}" },
        beyondViewportPageCount = 1,
        userScrollEnabled = totalEx > 1,
        flingBehavior = PagerDefaults.flingBehavior(
            state = pagerState,
            pagerSnapDistance = PagerSnapDistance.atMost(1),
            snapPositionalThreshold = 0.25f,
        ),
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
    ) { targetIdx ->
        val safeIdx = targetIdx.coerceIn(0, (exercises.size - 1).coerceAtLeast(0))
        val ex = exercises[safeIdx]
        val meta = exerciseById(ex.exerciseId)
        val sets = setsForIndex(safeIdx)
        val activeSetCount = sets.count { !it.skipped }
        val exName = meta?.name ?: ex.exerciseId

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        exName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isEditMode && onRemoveExercise != null) {
                        IconButton(
                            onClick = { onRemoveExercise(safeIdx) },
                            modifier = Modifier.size(36.dp),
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

            // Flat hairline-separated sets list; takes remaining height without outer cards.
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
                            if (!isEditMode && activeSetCount < sets.size) "$activeSetCount of ${sets.size} active"
                            else plural(sets.size, "set"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SecondaryActionButton(
                        text = "Add",
                        iconRes = R.drawable.ic_plus,
                        enabled = sets.size < MAX_SETS_PER_EXERCISE,
                        onClick = { onAddSet(safeIdx) },
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    for ((setIdx, set) in sets.withIndex()) {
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
                                            onOpenWeightPicker("$exName — Set ${setIdx + 1}", set.weightKg) { newKg ->
                                                onChangeWeight(safeIdx, setIdx, newKg)
                                            }
                                        }
                                    },
                                )
                            }

                            // Compact borderless reps stepper with comfortable touch targets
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
                                                onChangeReps(safeIdx, setIdx, (set.reps - 1).coerceAtLeast(1))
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
                                            .clickable(enabled = !set.skipped && set.reps < MAX_REPS, role = Role.Button) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onChangeReps(safeIdx, setIdx, (set.reps + 1).coerceAtMost(MAX_REPS))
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

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (!isEditMode && onToggleSkip != null) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (set.skipped) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clickable(role = Role.Button) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onToggleSkip(safeIdx, setIdx)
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
                                }

                                if (onDeleteSet != null && set.deletable) {
                                    IconButton(
                                        onClick = { onDeleteSet(safeIdx, setIdx) },
                                        modifier = Modifier.size(40.dp),
                                    ) {
                                        Icon(
                                            painterResource(R.drawable.ic_delete),
                                            contentDescription = if (isEditMode) "Remove set ${setIdx + 1}" else "Delete added set ${setIdx + 1}",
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

            footer?.invoke(safeIdx, activeSetCount)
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
