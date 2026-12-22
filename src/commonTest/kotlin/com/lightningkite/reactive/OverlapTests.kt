package com.lightningkite.reactive

import com.lightningkite.reactive.context.CoroutineScopeHelpers
import com.lightningkite.reactive.context.invoke
import com.lightningkite.reactive.context.reactiveSuspending
import com.lightningkite.reactive.core.LateInitSignal
import com.lightningkite.reactive.core.Signal
import com.lightningkite.reactive.core.rememberSuspending
import com.lightningkite.reactive.extensions.interceptWrite
import com.lightningkite.reactive.extensions.value
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Values that change while something is suspended waiting for them. */
class OverlapTests {
    @Test fun aRerunStillWaitsForWhatTheLastRunWaitedFor() = runTest {
        val slow = LateInitSignal<Int>()
        val other = Signal(1)
        val seen = mutableListOf<Pair<Int, Int>>()
        testContext {
            reactiveSuspending { seen += other() to slow() }
            other.value = 2
            slow.value = 5
            assertEquals(listOf(2 to 5), seen)
        }
    }

    @Test fun aRerunStillWaitsForWhatTheLastRunWaitedForWhenDispatched() = runTest {
        val slow = LateInitSignal<Int>()
        val other = Signal(1)
        val seen = mutableListOf<Pair<Int, Int>>()
        backgroundScope.reactiveSuspending { seen += other() to slow() }
        delay(1.seconds)
        other.value = 2
        delay(1.seconds)
        slow.value = 5
        delay(1.seconds)
        assertEquals(listOf(2 to 5), seen)
    }

    @Test fun aSupersededRunDoesNotReplaceTheNewerResult() = runTest {
        val id = Signal(1)
        val result = rememberSuspending(StandardTestDispatcher(testScheduler)) {
            val current = id()
            withContext(NonCancellable) { delay(if (current == 1) 500.milliseconds else 100.milliseconds) }
            current
        }
        val release = result.addListener { }
        delay(50.milliseconds)
        id.value = 2
        delay(1.seconds)
        assertEquals(2, result.state.getOrNull())
        release()
    }

    @Test fun aSupersededRunThatSwallowsItsCancellationDoesNotReplaceTheNewerResult() = runTest {
        val id = Signal(1)
        val result = rememberSuspending(StandardTestDispatcher(testScheduler)) {
            val current = id()
            if (current == 1) try {
                delay(500.milliseconds)
            } catch (e: CancellationException) {
                return@rememberSuspending -1
            }
            current
        }
        val release = result.addListener { }
        delay(50.milliseconds)
        id.value = 2
        delay(1.seconds)
        assertEquals(2, result.state.getOrNull())
        release()
    }

    @Test fun aRunThatChangesWhatItWaitedForRunsAgain() = runTest {
        val slow = LateInitSignal<Int>()
        val seen = mutableListOf<Int>()
        testContext {
            reactiveSuspending {
                val value = slow()
                seen += value
                if (value < 3) slow.value = value + 1
            }
            slow.value = 1
            assertEquals(listOf(1, 2, 3), seen)
        }
    }

    @Test fun aBoundValueSetBackWhileItSavesIsSentBack() = runTest {
        val stored = Signal(false)
        val slow = stored.interceptWrite {
            delay(100.milliseconds)
            value = it
        }
        val control = Signal(false)
        val page = object : CoroutineScopeHelpers {
            override val coroutineContext = backgroundScope.coroutineContext
        }
        with(page) { control bind slow }
        delay(1.seconds)
        control.value = true
        delay(50.milliseconds)
        control.value = false
        delay(1.seconds)
        assertEquals(false, stored.value)
    }
}
