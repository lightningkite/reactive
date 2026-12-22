package com.lightningkite.reactive.extensions

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt


public fun Double.toStringNoExponential(): String {
    // The sign is added last: toLong() loses it between -1 and 0, and rem() would put it in the decimals.
    val magnitude = abs(this)
    val preDecimal = magnitude.toLong().toString()
    val availableDigits = 10 - preDecimal.length
    val postDecimal = magnitude.rem(1).times(10.0.pow(availableDigits)).roundToInt()
    val unsigned =
        if (postDecimal == 0) preDecimal
        else preDecimal + "." + postDecimal.toString().padStart(availableDigits, '0').trimEnd('0')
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
