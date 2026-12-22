package com.lightningkite.reactive

import com.lightningkite.reactive.core.MutableReactive
import com.lightningkite.reactive.core.ReactiveState
import com.lightningkite.reactive.core.Signal
import com.lightningkite.reactive.extensions.asByte
import com.lightningkite.reactive.extensions.asDouble
import com.lightningkite.reactive.extensions.asFloat
import com.lightningkite.reactive.extensions.asInt
import com.lightningkite.reactive.extensions.asLong
import com.lightningkite.reactive.extensions.asShort
import com.lightningkite.reactive.extensions.commaString
import com.lightningkite.reactive.extensions.toStringNoExponential
import com.lightningkite.reactive.lensing.validation.MutableValidated
import com.lightningkite.reactive.lensing.validation.MutableValidatedValue
import com.lightningkite.reactive.lensing.validation.validated
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class NumberTextTests {
    @Test fun readsNegativeNumbers() {
        val text = Signal("-5")
        val reactive: MutableReactive<String> = text
        val validated: MutableValidated<String> = text.validated()

        assertEquals(ReactiveState<Double?>(-5.0), reactive.asDouble().state)
        assertEquals(ReactiveState<Float?>(-5f), reactive.asFloat().state)
        assertEquals(ReactiveState<Byte?>(-5), reactive.asByte().state)
        assertEquals(ReactiveState<Short?>(-5), reactive.asShort().state)
        assertEquals(ReactiveState<Int?>(-5), reactive.asInt().state)
        assertEquals(ReactiveState<Long?>(-5L), reactive.asLong().state)

        assertEquals(ReactiveState<Double?>(-5.0), validated.asDouble().state)
        assertEquals(ReactiveState<Float?>(-5f), validated.asFloat().state)
        assertEquals(ReactiveState<Byte?>(-5), validated.asByte().state)
        assertEquals(ReactiveState<Short?>(-5), validated.asShort().state)
        assertEquals(ReactiveState<Int?>(-5), validated.asInt().state)
        assertEquals(ReactiveState<Long?>(-5L), validated.asLong().state)
    }

    @Test fun formatsNegativeNumbers() {
        assertEquals("-123", (-123).commaString())
        assertEquals("-1,234", (-1234).commaString())
        assertEquals("-123,456", (-123456L).commaString())
        assertEquals("-123", (-123.0).commaString())
        assertEquals("-1,234.56", (-1234.56).commaString())
        assertEquals("-0.5", (-0.5).commaString())
        assertEquals("-0.5", (-0.5).toStringNoExponential())
        assertEquals("0", (-0.00000000001).toStringNoExponential())

        assertEquals("1,234.56", 1234.56.commaString())
        assertEquals("123,456", 123456.commaString())
        assertEquals("0", 0.0.commaString())
    }

    @Test fun roundingCarriesIntoTheWholePart() {
        assertEquals("435", 434.99999999999994.toStringNoExponential())
        assertEquals("-435", (-434.99999999999994).toStringNoExponential())
        assertEquals("1", 0.99999999999.toStringNoExponential())
        assertEquals("10", 9.99999999999.toStringNoExponential())
        assertEquals("123,456,790", 123456789.96.commaString())
        assertEquals("1,234,567,891", 1234567890.6.commaString())

        assertEquals("0.05", 0.05.toStringNoExponential())
        assertEquals("123456789.5", 123456789.5.toStringNoExponential())
        assertEquals("112348224342", 112348224342.0.toStringNoExponential())
        assertEquals("4503599627370497", 4503599627370497.0.toStringNoExponential())
    }

    @Test fun refusesWhatIsNotANumber() {
        for (value in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException> { value.toStringNoExponential() }
        }
    }

    @Test fun writesNegativeNumbersThatReadBack() = runTest {
        val text = Signal("")
        val number = (text as MutableReactive<String>).asDouble()
        number.set(-1234.5)
        assertEquals("-1,234.5", text.value)
        assertEquals(ReactiveState<Double?>(-1234.5), number.state)
    }

    private fun typing(number: (Signal<String>) -> MutableReactive<Double?>) {
        val text = Signal("")
        val saved = Signal<Double?>(null)
        testContext {
            number(text) bind saved
            for ((typed, expected) in listOf(
                "-" to null,
                "-0" to 0.0,
                "-0." to 0.0,
                "-0.5" to -0.5,
                "-" to null,
                "" to null,
                "1" to 1.0,
                "1." to 1.0,
                "1.0" to 1.0,
                "1.05" to 1.05,
            )) {
                text.value = typed
                assertEquals(typed, text.value)
                assertEquals(expected, saved.value, typed)
            }
        }
    }

    @Test fun halfTypedTextStaysAsTyped() {
        typing { (it as MutableReactive<String>).asDouble() }
        typing { it.asDouble() }
        typing { (it.validated() as MutableValidated<String>).asDouble() }
        typing { (it.validated() as MutableValidatedValue<String>).asDouble() }
    }

    @Test fun halfTypedTextStaysAsTypedOverAWholeNumber() {
        for (number in listOf<(Signal<String>) -> MutableReactive<Double?>>(
            { (it as MutableReactive<String>).asDouble() },
            { it.asDouble() },
        )) {
            val text = Signal("")
            val saved = Signal<Int?>(null)
            testContext {
                number(text) bind saved.asDouble()
                for ((typed, expected) in listOf("-" to null, "-0" to 0, "-05" to -5, "1." to 1)) {
                    text.value = typed
                    assertEquals(typed, text.value)
                    assertEquals(expected, saved.value, typed)
                }
            }
        }
    }
}
