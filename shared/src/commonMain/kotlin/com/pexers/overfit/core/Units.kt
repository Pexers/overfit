package com.pexers.overfit.core

import kotlin.math.abs
import kotlin.math.round

const val UNIT_KG = "kg"
const val UNIT_LBS = "lbs"
const val KG_TO_LBS = 2.20462262185
const val MAX_WEIGHT_KG = 2000.0

val UNITS: List<String> = listOf(UNIT_KG, UNIT_LBS)

fun normalizeUnit(unit: String?): String = if (unit == UNIT_LBS) UNIT_LBS else UNIT_KG

/** Rounds canonical weight in kg to 3 decimals so KG and lbs round-trip cleanly. */
fun roundKg(kg: Double): Double {
    if (kg.isNaN() || kg.isInfinite() || kg <= 0.0) return 0.0
    val clamped = kg.coerceAtMost(MAX_WEIGHT_KG)
    return round(clamped * 1000.0) / 1000.0
}

/** Rounds cumulative volume in kg to 3 decimals without the single-lift weight ceiling. */
fun roundVolumeKg(volumeKg: Double): Double {
    if (volumeKg.isNaN() || volumeKg.isInfinite() || volumeKg <= 0.0) return 0.0
    return round(volumeKg * 1000.0) / 1000.0
}

fun toKg(value: Double, unit: String): Double {
    if (value.isNaN() || value.isInfinite() || value <= 0.0) return 0.0
    val raw = if (normalizeUnit(unit) == UNIT_LBS) value / KG_TO_LBS else value
    return roundKg(raw)
}

fun fromKg(kg: Double, unit: String): Double {
    val clean = roundKg(kg)
    return if (normalizeUnit(unit) == UNIT_LBS) {
        round(clean * KG_TO_LBS * 10.0) / 10.0
    } else {
        round(clean * 100.0) / 100.0
    }
}

fun formatNumber(value: Double, maxDecimals: Int = 2): String {
    if (value.isNaN() || value.isInfinite() || abs(value) < 0.0005) return "0"
    val factor = when (maxDecimals) {
        0 -> 1.0
        1 -> 10.0
        else -> 100.0
    }
    val rounded = round(value * factor) / factor
    val whole = rounded.toLong()
    if (abs(rounded - whole.toDouble()) < 0.0005) return whole.toString()
    val scaled = round(abs(rounded) * factor).toLong()
    val intPart = scaled / factor.toLong()
    val fracPart = (scaled % factor.toLong()).toString().padStart(maxDecimals, '0').trimEnd('0')
    val sign = if (rounded < 0) "-" else ""
    return if (fracPart.isEmpty()) "$sign$intPart" else "$sign$intPart.$fracPart"
}

fun formatWeightNumber(kg: Double, unit: String): String {
    val u = normalizeUnit(unit)
    val decimals = if (u == UNIT_LBS) 1 else 2
    return formatNumber(fromKg(kg, u), decimals)
}

fun formatWeight(kg: Double, unit: String): String {
    val u = normalizeUnit(unit)
    return "${formatWeightNumber(kg, u)} $u"
}

fun formatVolume(volumeKg: Double, unit: String): String {
    val u = normalizeUnit(unit)
    val converted = if (u == UNIT_LBS) volumeKg * KG_TO_LBS else volumeKg
    val value = when {
        converted >= 1_000_000.0 -> "${formatNumber(converted / 1_000_000.0, 1)}M"
        converted >= 1000.0 -> "${formatNumber(converted / 1000.0, 1)}k"
        else -> formatNumber(converted, 0)
    }
    return "$value $u"
}
