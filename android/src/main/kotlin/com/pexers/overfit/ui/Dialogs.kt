package com.pexers.overfit.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pexers.overfit.R
import com.pexers.overfit.app
import com.pexers.overfit.core.CATEGORIES
import com.pexers.overfit.core.DAYS
import com.pexers.overfit.core.Exercise
import com.pexers.overfit.core.ExerciseGroup
import com.pexers.overfit.core.LoggedSet
import com.pexers.overfit.core.PlannedExercise
import com.pexers.overfit.core.UNITS
import com.pexers.overfit.core.UNIT_KG
import com.pexers.overfit.core.WEIGHT_BANDS
import com.pexers.overfit.core.WorkoutTemplate
import com.pexers.overfit.core.categoryLabel
import com.pexers.overfit.core.exerciseById
import com.pexers.overfit.core.formatPlannedSetsSummary
import com.pexers.overfit.core.formatWeight
import com.pexers.overfit.core.formatWeightNumber
import com.pexers.overfit.core.searchExerciseGroups
import com.pexers.overfit.core.toKg
import com.pexers.overfit.core.weightPresetForKg
import com.pexers.overfit.update.ReleaseUpdate
import kotlin.math.abs

fun plural(n: Int, word: String): String = "$n $word${if (n == 1) "" else "s"}"

const val MAX_PREVIEW_EXERCISES = 4

fun workoutSummaryLine(exercises: List<PlannedExercise>): String {
    if (exercises.isEmpty()) return "No exercises yet"
    val totalSets = exercises.sumOf { it.sets.size }
    return "${plural(exercises.size, "exercise")} · ${plural(totalSets, "set")}"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExercisePreviewList(
    exercises: List<PlannedExercise>,
    onInspectExercise: ((Exercise) -> Unit)? = null,
    onMore: (() -> Unit)? = null,
) {
    if (exercises.isEmpty()) return
    // Cap at 4 pills; when 5+ exist, show 3 + "+N more" so we never show an awkward "+1 more".
    val cap = if (exercises.size <= MAX_PREVIEW_EXERCISES) exercises.size else MAX_PREVIEW_EXERCISES - 1
    val visible = exercises.take(cap)
    val remaining = exercises.size - visible.size
    val interactive = onInspectExercise != null

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (item in visible) {
            val meta = exerciseById(item.exerciseId)
            val name = meta?.name ?: item.exerciseId
            if (interactive) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = if (meta != null) Modifier.clickable { onInspectExercise(meta) } else Modifier,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(12.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )
                        Text(
                            text = formatPlannedSetsSummary(item.sets),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(end = 6.dp, top = 1.dp, bottom = 1.dp),
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = formatPlannedSetsSummary(item.sets),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
        }
        if (remaining > 0) {
            if (interactive) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = if (onMore != null) Modifier.clickable(onClick = onMore) else Modifier,
                ) {
                    Text(
                        text = "+$remaining more",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            } else {
                Text(
                    text = "+$remaining more",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 1.dp, bottom = 1.dp),
                )
            }
        }
    }
}

/**
 * Standard compact header bar used across all full-screen views (Workout Editor, Exercise Stage,
 * Active Training, Exercise Picker, Settings) so navigation & actions always sit in predictable slots:
 *   Left: back/close icon button + title
 *   Right: optional secondary action(s) + optional primary pill button
 */
@Composable
fun ScreenHeaderBar(
    title: String,
    onBack: (() -> Unit)? = null,
    backIconRes: Int = R.drawable.ic_left,
    backContentDescription: String = "Back",
    actions: @Composable () -> Unit = {},
) {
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
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        painter = painterResource(backIconRes),
                        contentDescription = backContentDescription,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            actions()
        }
    }
}

/** Standard compact primary action pill (consistent height, padding, and icon spacing). */
@Composable
fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    iconRes: Int? = null,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(38.dp),
        shape = RoundedCornerShape(999.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
    ) {
        if (iconRes != null) {
            Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

/** Standard compact secondary action pill (matches [PrimaryActionButton] geometry). */
@Composable
fun SecondaryActionButton(
    text: String,
    onClick: () -> Unit,
    iconRes: Int? = null,
    trailingIconRes: Int? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(38.dp),
        shape = RoundedCornerShape(999.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
        colors = if (destructive) {
            ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
        } else {
            ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
        },
        border = BorderStroke(
            1.dp,
            if (destructive) MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        if (iconRes != null) {
            Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        if (trailingIconRes != null) {
            Spacer(Modifier.width(4.dp))
            Icon(painterResource(trailingIconRes), contentDescription = null, modifier = Modifier.size(14.dp))
        }
    }
}

fun formatDuration(sec: Long): String {
    val s = sec.coerceAtLeast(0L)
    val m = s / 60
    val r = s % 60
    return if (m >= 60) {
        val h = m / 60
        "${h}h ${(m % 60).toString().padStart(2, '0')}m"
    } else {
        "${m.toString().padStart(2, '0')}:${r.toString().padStart(2, '0')}"
    }
}

/**
 * Distinct exercise taxonomy: Category rendered as a subtle pill, Equipment as plain unboxed text.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseTaxonomyRow(
    exercise: Exercise,
    modifier: Modifier = Modifier,
    centered: Boolean = false,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp, if (centered) Alignment.CenterHorizontally else Alignment.Start),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Text(
                text = categoryLabel(exercise.category),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        if (exercise.equipment.isNotEmpty()) {
            Text(
                text = exercise.equipment,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoggedSetChipsRow(
    sets: List<LoggedSet>,
    unit: String,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (s in sets) {
            if (s.weightKg > 0.0) {
                WeightChip(
                    weightKg = s.weightKg,
                    unit = unit,
                    extraText = "× ${s.reps}",
                    compact = true,
                    skipped = s.skipped,
                )
            } else {
                RepsChip(
                    reps = s.reps,
                    compact = true,
                    skipped = s.skipped,
                )
            }
        }
    }
}

@Composable
fun RepsChip(
    reps: Int,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    skipped: Boolean = false,
) {
    val textColor = if (skipped) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    val decoration = if (skipped) TextDecoration.LineThrough else TextDecoration.None
    Surface(
        shape = RoundedCornerShape(if (compact) 6.dp else 8.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.alpha(if (skipped) 0.58f else 1f),
    ) {
        Text(
            text = plural(reps, "rep"),
            style = if (compact) MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp) else MaterialTheme.typography.labelLarge,
            fontWeight = if (compact) FontWeight.SemiBold else FontWeight.Bold,
            color = textColor,
            textDecoration = decoration,
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 10.dp,
                vertical = if (compact) 3.dp else 6.dp,
            ),
        )
    }
}

/**
 * Color-coded weight chip with the weight band's color cleanly placed on the LEFT side
 * (never a number inside a colored square). Reads clearly during training in both light & dark themes.
 */
@Composable
fun WeightChip(
    weightKg: Double,
    unit: String,
    modifier: Modifier = Modifier,
    extraText: String? = null,
    compact: Boolean = false,
    skipped: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val preset = remember(weightKg) { weightPresetForKg(weightKg) }
    val railColor = preset?.let { parseHexColor(it.colorHex) } ?: MaterialTheme.colorScheme.outline
    val label = if (weightKg > 0.0) formatWeight(weightKg, unit) else "0 $unit"
    val textColor = if (skipped) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    val decoration = if (skipped) TextDecoration.LineThrough else TextDecoration.None

    Surface(
        shape = RoundedCornerShape(if (compact) 6.dp else 10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = (if (onClick != null) modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick) else modifier)
            .alpha(if (skipped) 0.58f else 1f),
    ) {
        Row(
            modifier = Modifier
                .then(if (compact) Modifier else Modifier.widthIn(min = 104.dp))
                .padding(
                    start = if (compact) 6.dp else 10.dp,
                    end = if (compact) 6.dp else 14.dp,
                    top = if (compact) 3.dp else 8.dp,
                    bottom = if (compact) 3.dp else 8.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(if (compact) 3.dp else 4.dp)
                    .height(if (compact) 11.dp else 18.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(railColor)
                    .then(
                        if (preset?.needsBorder == true) {
                            Modifier.border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp))
                        } else {
                            Modifier
                        },
                    ),
            )
            Text(
                text = label,
                style = if (compact) MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp) else MaterialTheme.typography.labelLarge,
                fontWeight = if (compact) FontWeight.SemiBold else FontWeight.Bold,
                color = textColor,
                textDecoration = decoration,
                maxLines = 1,
                softWrap = false,
            )
            if (!extraText.isNullOrBlank()) {
                Text(
                    text = extraText,
                    style = if (compact) MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp) else MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textDecoration = decoration,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * 7-day selector strip shared across Plan and Train.
 * Clearly highlights today's weekday with a warm tint + dot and preserves contrast on the selected day.
 */
@Composable
fun WeekdayStrip(
    selectedDay: String,
    todayDayId: String,
    dateLabelByDay: Map<String, String>,
    locked: Boolean,
    onSelect: (String) -> Unit,
) {
    val dark = LocalOverfitDarkTheme.current
    val todayBg = if (dark) OverfitTodayBgDark else OverfitTodayBgLight
    val todayBorder = if (dark) OverfitTodayBorderDark else OverfitTodayBorderLight
    val gold = if (dark) OverfitGoldDark else OverfitGoldLight

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (day in DAYS) {
            val isSelected = day.id == selectedDay
            val isToday = day.id == todayDayId
            val dateLabel = dateLabelByDay[day.id].orEmpty()

            val bg = when {
                isSelected -> MaterialTheme.colorScheme.primary
                isToday -> todayBg
                else -> MaterialTheme.colorScheme.surfaceContainer
            }
            val fg = when {
                isSelected -> MaterialTheme.colorScheme.onPrimary
                else -> MaterialTheme.colorScheme.onSurface
            }
            val border = when {
                isSelected -> MaterialTheme.colorScheme.primary
                isToday -> todayBorder
                else -> Color.Transparent
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = bg,
                border = if (border != Color.Transparent) BorderStroke(1.dp, border) else null,
                modifier = Modifier
                    .weight(1f)
                    .clickable(enabled = !locked) { onSelect(day.id) },
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = day.shortLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        color = fg,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (isToday) {
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) MaterialTheme.colorScheme.onPrimary else gold),
                            )
                        }
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            color = if (isSelected) fg.copy(alpha = 0.88f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WeightPickerDialog(
    title: String,
    currentKg: Double,
    unit: String,
    onSelectKg: (Double) -> Unit,
    onDismiss: () -> Unit,
) {
    var customText by remember(currentKg, unit) {
        mutableStateOf(if (currentKg > 0.0) formatWeightNumber(currentKg, unit) else "")
    }
    val activePreset = remember(currentKg) { weightPresetForKg(currentKg) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = if (unit == UNIT_KG) {
                        "Quick color-coded ranges converted to exact KG, or enter any custom value."
                    } else {
                        "Quick color-coded ranges (5–90 lbs), or enter any custom value."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = customText,
                        onValueChange = { customText = it },
                        singleLine = true,
                        label = { Text("Custom ($unit)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            val parsed = customText.trim().toDoubleOrNull()
                            val kg = if (parsed != null && parsed >= 0.0) toKg(parsed, unit) else 0.0
                            onSelectKg(kg)
                        },
                    ) {
                        Text("Apply")
                    }
                }

                // Quick bodyweight preset (0)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (currentKg <= 0.0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background,
                    border = BorderStroke(
                        width = if (currentKg <= 0.0) 1.5.dp else 1.dp,
                        color = if (currentKg <= 0.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.fillMaxWidth().clickable { onSelectKg(0.0) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Bodyweight", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text("0 $unit", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                for (band in WEIGHT_BANDS) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (preset in band.presets()) {
                            val selected = activePreset != null && abs(activePreset.lbs - preset.lbs) < 0.01
                            val railColor = parseHexColor(preset.colorHex)
                            val primaryText = if (unit == UNIT_KG) {
                                "${formatWeightNumber(preset.weightKg, UNIT_KG)} kg"
                            } else {
                                "${formatWeightNumber(preset.weightKg, "lbs")} lb"
                            }
                            val subText = if (unit == UNIT_KG) "${preset.lbs.toString().removeSuffix(".0")} lb" else preset.adderLabel.replace("Empty handle", "Handle")

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onSelectKg(preset.weightKg) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .height(24.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(railColor)
                                            .then(
                                                if (preset.needsBorder) {
                                                    Modifier.border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp))
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                    )
                                    Column {
                                        Text(
                                            text = primaryText,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                        Text(
                                            text = subText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
fun ExerciseAssetImage(
    file: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    fullSize: Boolean = false,
) {
    val images = LocalContext.current.app.images
    var bitmap by remember(file, fullSize) { mutableStateOf(images.getCached(file, fullSize)) }
    LaunchedEffect(file, fullSize) {
        if (bitmap == null) bitmap = images.load(file, fullSize)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(OverfitArtBg),
        contentAlignment = Alignment.Center,
    ) {
        bitmap?.let {
            Image(
                bitmap = it,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            )
        }
    }
}

@Composable
fun ExercisePickerScreen(
    onPick: (Exercise) -> Unit,
    onBack: () -> Unit,
) {
    var selectedCategory by rememberSaveable { mutableStateOf("all") }
    var categoryMenuOpen by remember { mutableStateOf(false) }
    val searchState = rememberTextFieldState()
    val searchQuery = searchState.text.toString()
    var groupIndices by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    val filteredGroups = remember(selectedCategory, searchQuery) {
        searchExerciseGroups(searchQuery, selectedCategory)
    }
    val trimmedQuery = searchQuery.trim()
    val showCategoryDividers = remember(filteredGroups) {
        filteredGroups.map { it.exercises.first().category }.toSet().size > 1
    }
    val currentCategoryLabel = remember(selectedCategory) {
        if (selectedCategory == "all") "All categories" else categoryLabel(selectedCategory)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeaderBar(
            title = "Add exercise",
            onBack = onBack,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 10.dp, end = if (searchQuery.isNotEmpty()) 4.dp else 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    BasicTextField(
                        state = searchState,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.weight(1f),
                        decorator = { inner ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search exercise…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                inner()
                            }
                        },
                    )
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchState.clearText() },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = "Clear search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }

            Box {
                OutlinedButton(
                    onClick = { categoryMenuOpen = true },
                    modifier = Modifier.height(42.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                ) {
                    Text(currentCategoryLabel, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
                DropdownMenu(
                    expanded = categoryMenuOpen,
                    onDismissRequest = { categoryMenuOpen = false },
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                "All categories",
                                fontWeight = if (selectedCategory == "all") FontWeight.Bold else FontWeight.Normal,
                            )
                        },
                        onClick = {
                            selectedCategory = "all"
                            categoryMenuOpen = false
                        },
                    )
                    for (cat in CATEGORIES) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    cat.label,
                                    fontWeight = if (selectedCategory == cat.id) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                selectedCategory = cat.id
                                categoryMenuOpen = false
                            },
                        )
                    }
                }
            }
        }

        if (filteredGroups.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (trimmedQuery.isNotEmpty()) {
                        "No exercises match \"$trimmedQuery\"."
                    } else {
                        "No exercises in this category yet."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val groupedByCategory = remember(filteredGroups) {
                val sections = linkedMapOf<String, MutableList<ExerciseGroup>>()
                for (g in filteredGroups) {
                    val cat = g.exercises.first().category
                    sections.getOrPut(cat) { mutableListOf() }.add(g)
                }
                sections.entries.toList()
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                for ((catId, groupsInCat) in groupedByCategory) {
                    if (showCategoryDividers) {
                        item(key = "cat_$catId") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                HorizontalDivider(
                                    modifier = Modifier.weight(1f),
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                                Text(
                                    text = categoryLabel(catId).uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                HorizontalDivider(
                                    modifier = Modifier.weight(1f),
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                        }
                    }

                    items(groupsInCat, key = { it.id }) { group ->
                        val members = group.exercises
                        val idx = (groupIndices[group.id] ?: 0).coerceIn(0, members.lastIndex)
                        val current = members[idx]

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onPick(current) }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    if (current.frames.isNotEmpty()) {
                                        ExerciseAssetImage(
                                            file = current.frames.first().file,
                                            contentDescription = current.name,
                                            modifier = Modifier.size(84.dp),
                                        )
                                    }
                                    if (members.size > 1) {
                                        // Stack all variations in a single Box so the card keeps the height
                                        // of its tallest member and the arrow bar never shifts vertically.
                                        Box(
                                            modifier = Modifier.weight(1f).heightIn(min = 84.dp),
                                            contentAlignment = Alignment.TopStart,
                                        ) {
                                            for ((memberIdx, member) in members.withIndex()) {
                                                val isCurrent = memberIdx == idx
                                                Column(
                                                    verticalArrangement = Arrangement.SpaceBetween,
                                                    modifier = (if (isCurrent) {
                                                        Modifier.fillMaxWidth()
                                                    } else {
                                                        Modifier
                                                            .fillMaxWidth()
                                                            .alpha(0f)
                                                            .clearAndSetSemantics {}
                                                    }).heightIn(min = 84.dp),
                                                ) {
                                                    Text(
                                                        member.name,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                    Spacer(Modifier.height(6.dp))
                                                    ExerciseTaxonomyRow(exercise = member)
                                                }
                                            }
                                        }
                                    } else {
                                        Column(
                                            modifier = Modifier.weight(1f).heightIn(min = 84.dp),
                                            verticalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                current.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            ExerciseTaxonomyRow(exercise = current)
                                        }
                                    }
                                }
                                if (members.size > 1) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        IconButton(
                                            onClick = {
                                                val prev = (idx - 1 + members.size) % members.size
                                                groupIndices = groupIndices + (group.id to prev)
                                            },
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_left),
                                                contentDescription = "Previous variation",
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        Text(
                                            text = "${idx + 1} / ${members.size}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        IconButton(
                                            onClick = {
                                                val next = (idx + 1) % members.size
                                                groupIndices = groupIndices + (group.id to next)
                                            },
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_right),
                                                contentDescription = "Next variation",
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
        }
    }
}

@Composable
fun ImageZoomDialog(
    file: String,
    caption: String,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.82f))
                .clickable(onClick = onDismiss)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ExerciseAssetImage(
                    file = file,
                    contentDescription = caption,
                    fullSize = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                )
                if (caption.isNotBlank()) {
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFF4F3EC),
                    )
                }
            }
        }
    }
}

@Composable
fun ExerciseInspectorDialog(
    exercise: Exercise,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(exercise.name)
                ExerciseTaxonomyRow(exercise = exercise)
            }
        },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for (frame in exercise.frames) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ExerciseAssetImage(
                            file = frame.file,
                            contentDescription = "${exercise.name} — ${frame.label}",
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                            fullSize = true,
                        )
                        Text(
                            text = frame.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}

@Composable
fun SettingsScreen(
    darkTheme: Boolean,
    unit: String,
    driveConnected: Boolean,
    appVersion: String,
    onDarkThemeChange: (Boolean) -> Unit,
    onUnitChange: (String) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onOpenDrive: () -> Unit,
    onCheckUpdates: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ScreenHeaderBar(
            title = "Settings",
            onBack = onBack,
        )
        Spacer(Modifier.height(4.dp))

        // Appearance row with Sun / Moon icon pill
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text("Appearance", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    if (darkTheme) "Dark mode" else "Light mode",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ThemeIconButton(
                        iconRes = R.drawable.ic_sun,
                        contentDescription = "Light mode",
                        selected = !darkTheme,
                        onClick = { onDarkThemeChange(false) },
                    )
                    ThemeIconButton(
                        iconRes = R.drawable.ic_moon,
                        contentDescription = "Dark mode",
                        selected = darkTheme,
                        onClick = { onDarkThemeChange(true) },
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Weight unit row with compact KG / LBS segmented pill
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text("Weight unit", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    if (unit == UNIT_KG) "Kilograms" else "Pounds",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (u in UNITS) {
                        val isSelected = unit == u
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .clickable { onUnitChange(u) }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = u.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Backup & restore
        SettingsActionRow(
            title = "Export JSON backup",
            subtitle = "Save your workouts and PR history to a file",
            onClick = onExportBackup,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsActionRow(
            title = "Import JSON backup",
            subtitle = "Restore workouts and history from a saved backup",
            onClick = onImportBackup,
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Google Drive sync
        SettingsActionRow(
            title = "Google Drive sync",
            subtitle = if (driveConnected) "Connected — manage or sync now" else "Not connected — tap to sign in",
            onClick = onOpenDrive,
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // App updates
        SettingsActionRow(
            title = "Check for updates",
            subtitle = "Installed version $appVersion",
            onClick = onCheckUpdates,
        )

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun ThemeIconButton(
    iconRes: Int,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .semantics { this.selected = selected }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
fun DriveSyncDialog(
    connected: Boolean,
    syncing: Boolean,
    quarterCount: Int,
    syncError: String?,
    canOverwriteCloud: Boolean,
    onConnectOrSync: () -> Unit,
    onOverwriteCloud: () -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit,
) {
    var confirmOverwrite by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Google Drive sync") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Sync your workouts and workout history in a private app folder inside your Google Drive.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Status", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = when {
                                    !connected -> "Not connected"
                                    syncing -> "Syncing…"
                                    syncError != null -> "Attention needed"
                                    else -> "Connected"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Files", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "Plan + ${plural(quarterCount, "history file")}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                if (!syncError.isNullOrBlank()) {
                    Text(syncError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                if (connected && canOverwriteCloud) {
                    OutlinedButton(
                        onClick = { confirmOverwrite = true },
                        enabled = !syncing,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    ) {
                        Text("Replace unreadable cloud file")
                    }
                }
            }
        },
        dismissButton = {
            if (connected) {
                TextButton(
                    onClick = onDisconnect,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Disconnect") }
            } else {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
        confirmButton = {
            Button(onClick = onConnectOrSync, enabled = !syncing) {
                Text(if (connected) "Sync now" else "Connect")
            }
        },
    )

    if (confirmOverwrite) {
        ConfirmDialog(
            title = "Replace unreadable cloud file?",
            message = "Overwrites any unreadable Overfit file in Google Drive with this device's data. Valid workout history stays intact.",
            confirmLabel = "Replace cloud file",
            onConfirm = {
                confirmOverwrite = false
                onOverwriteCloud()
            },
            onDismiss = { confirmOverwrite = false },
        )
    }
}

@Composable
fun UpdateDialog(
    update: ReleaseUpdate,
    downloading: Boolean,
    progress: Float,
    error: String?,
    onInstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        title = { Text("Update available (${update.tag})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = update.notes.ifBlank { "A newer version of Overfit is ready to download and install from GitHub Releases." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (downloading) {
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "Downloading & verifying SHA-256… ${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!error.isNullOrBlank()) {
                    Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !downloading) { Text("Later") }
        },
        confirmButton = {
            Button(onClick = onInstall, enabled = !downloading) {
                Text("Download & install")
            }
        },
    )
}

@Composable
fun WorkoutOptionsDialog(
    workout: WorkoutTemplate,
    totalWorkouts: Int,
    canDuplicate: Boolean,
    onDuplicate: () -> Unit,
    onShareSingle: () -> Unit,
    onShareAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                workout.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (canDuplicate) {
                    WorkoutOptionCard(
                        iconRes = R.drawable.ic_copy,
                        title = "Duplicate workout",
                        subtitle = "Create a copy you can customize independently",
                        onClick = onDuplicate,
                    )
                }
                WorkoutOptionCard(
                    iconRes = R.drawable.ic_share,
                    title = "Share \"${workout.name}\"",
                    subtitle = "Only this workout (${workoutSummaryLine(workout.exercises)}) · no statistics",
                    onClick = onShareSingle,
                )
                if (totalWorkouts > 1) {
                    WorkoutOptionCard(
                        iconRes = R.drawable.ic_plan,
                        title = "Share full workout plan",
                        subtitle = "All ${plural(totalWorkouts, "workout")} and weekly schedule · no statistics",
                        onClick = onShareAll,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun WorkoutOptionCard(
    iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    destructive: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = if (destructive) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) {
                Text(confirmLabel)
            }
        },
    )
}
