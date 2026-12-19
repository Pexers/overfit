package com.pexers.overfit.core

internal expect fun parseJson(text: String): Any?

internal expect fun writeJson(value: Any?): String

internal fun Map<*, *>.string(key: String): String? = this[key] as? String

internal fun Map<*, *>.number(key: String): Double? = (this[key] as? Number)?.toDouble()

internal fun Map<*, *>.int(key: String): Int? = number(key)?.takeIf { it % 1.0 == 0.0 }?.coerceIn(-1e9, 1e9)?.toInt()

internal fun Map<*, *>.bool(key: String): Boolean? = this[key] as? Boolean
