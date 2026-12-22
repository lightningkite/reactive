package com.lightningkite.reactive.extensions

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong


public fun Double.toStringNoExponential(): String {
    require(isFinite()) { "Only finite numbers can be written as digits, not $this" }
    // The sign is added last: -0.5 has none in its whole part.
    val magnitude = abs(this)
    val decimals = (10 - magnitude.toLong().toString().length).coerceAtLeast(0)
    val scaled = magnitude * 10.0.pow(decimals)
    // On iOS, roundToLong() changes odd whole numbers above 2^52.
    val rounded = if (scaled.rem(1) == 0.0) scaled.toLong() else scaled.roundToLong()
    val digits = rounded.toString().padStart(decimals + 1, '0')
    val whole = digits.dropLast(decimals)
    val fraction = digits.takeLast(decimals).trimEnd('0')
    val unsigned = if (fraction.isEmpty()) whole else "$whole.$fraction"
    return if (this < 0 && unsigned != "0") "-$unsigned" else unsigned
}

private fun String.groupThousands(): String {
    val sign = if (startsWith('-')) "-" else ""
    val whole = removePrefix("-").substringBefore('.')
    val decimals = removePrefix("-").removePrefix(whole)
    return sign + whole.reversed().chunked(3).joinToString(",").reversed() + decimals
}

public fun Double.commaString(): String = toStringNoExponential().groupThousands()
public fun Int.commaString(): String = toString().groupThousands()
public fun Long.commaString(): String = toString().groupThousands()
