package com.pexers.overfit.core

import kotlin.math.abs

data class WeightBand(
    val id: String,
    val name: String,
    val colorHex: String,
    val needsBorder: Boolean,
    val weightsLbs: List<Double>,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "name" to name,
        "colorHex" to colorHex,
        "needsBorder" to needsBorder,
        "weightsLbs" to weightsLbs,
        "presets" to presets().map { it.toMap() },
    )

    fun presets(): List<WeightPreset> = weightsLbs.mapIndexed { idx, lbs ->
        val adder = when (idx) {
            0 -> "Empty handle"
            1 -> "+1 adder"
            else -> "+2 adders"
        }
        WeightPreset(
            bandId = id,
            colorName = name,
            colorHex = colorHex,
            needsBorder = needsBorder,
            lbs = lbs,
            weightKg = roundKg(lbs / KG_TO_LBS),
            adderLabel = adder,
        )
    }
}

data class WeightPreset(
    val bandId: String,
    val colorName: String,
    val colorHex: String,
    val needsBorder: Boolean,
    val lbs: Double,
    val weightKg: Double,
    val adderLabel: String,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "bandId" to bandId,
        "colorName" to colorName,
        "colorHex" to colorHex,
        "needsBorder" to needsBorder,
        "lbs" to lbs,
        "weightKg" to weightKg,
        "adderLabel" to adderLabel,
    )
}

/**
 * Adjustable dumbbell preset ranges (5–90 lbs) matching the physical color-coded weight chart.
 * Weights convert cleanly to exact KG when KG mode is selected so color rails always match physical slots.
 */
val WEIGHT_BANDS: List<WeightBand> = listOf(
    WeightBand("handle", "Handle", "#7D837B", false, listOf(5.0, 7.5, 10.0)),
    WeightBand("black-1", "Black", "#232522", false, listOf(15.0, 17.5, 20.0)),
    WeightBand("white", "White", "#FFFFFF", true, listOf(25.0, 27.5, 30.0)),
    WeightBand("purple", "Purple", "#9E53A3", false, listOf(35.0, 37.5, 40.0)),
    WeightBand("green", "Green", "#35945B", false, listOf(45.0, 47.5, 50.0)),
    WeightBand("yellow", "Yellow", "#E3CB3A", false, listOf(55.0, 57.5, 60.0)),
    WeightBand("blue", "Blue", "#43AEE1", false, listOf(65.0, 67.5, 70.0)),
    WeightBand("red", "Red", "#D94B43", false, listOf(75.0, 77.5, 80.0)),
    WeightBand("black-2", "Black", "#232522", false, listOf(85.0, 87.5, 90.0)),
)

val WEIGHT_PRESETS: List<WeightPreset> = WEIGHT_BANDS.flatMap { it.presets() }

private const val WEIGHT_MATCH_TOLERANCE_KG = 0.03

/**
 * Matches a canonical weight in kg to its color-coded preset band (within rounding tolerance),
 * or returns null for custom weights outside the 5–90 lbs preset chart.
 */
fun weightPresetForKg(weightKg: Double): WeightPreset? {
    if (weightKg <= 0.0 || weightKg.isNaN() || weightKg.isInfinite()) return null
    var best: WeightPreset? = null
    var bestDiff = WEIGHT_MATCH_TOLERANCE_KG
    for (preset in WEIGHT_PRESETS) {
        val diff = abs(preset.weightKg - weightKg)
        if (diff <= bestDiff) {
            bestDiff = diff
            best = preset
        }
    }
    return best
}
