package com.lightningkite.reactive

import com.lightningkite.reactive.context.DependencyChangeListener
import com.lightningkite.reactive.context.invoke
import com.lightningkite.reactive.context.exception
import com.lightningkite.reactive.context.reactive
import com.lightningkite.reactive.context.reactiveSuspending
import com.lightningkite.reactive.context.state
import com.lightningkite.reactive.core.LateInitSignal
import com.lightningkite.reactive.core.RawReactive
import com.lightningkite.reactive.core.ReactiveState
import com.lightningkite.reactive.core.Signal
import com.lightningkite.reactive.core.rememberSuspending
import com.lightningkite.reactive.extensions.value
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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

    @Test fun twoReadsWaitingForOneValueBothGetIt() = runTest {
        val slow = LateInitSignal<Int>()
        val seen = mutableListOf<List<Int>>()
        testContext {
            reactiveSuspending { seen += coroutineScope { listOf(async { slow() }, async { slow() }).awaitAll() } }
            slow.value = 5
            assertEquals(listOf(listOf(5, 5)), seen)
        }
    }

    @Test fun aRunWhoseValueGoesBackToLoadingDoesNotShowAResult() = runTest {
        val source = RawReactive(ReactiveState(1))
        val result = rememberSuspending(StandardTestDispatcher(testScheduler)) {
            source().also { delay(100.milliseconds) }
        }
        val release = result.addListener { }
        delay(50.milliseconds)
        source.state = ReactiveState.notReady
        delay(1.seconds)
        assertEquals(ReactiveState.notReady, result.state)
        source.state = ReactiveState(2)
        delay(1.seconds)
        assertEquals(ReactiveState(2), result.state)
        release()
    }

    @Test fun aListenerThatDoesNotRerunHoldsWhatReloadsOnce() = runTest {
        val source = RawReactive(ReactiveState(1))
        // Like a button's action: it runs when pressed, not when what it read changes.
        val button = object : DependencyChangeListener() {
            override fun onDependencyChange() {}
            suspend fun press() {
                dependencyBlockStart()
                withContext(this) { source() }
                dependencyBlockEnd()
            }
        }
        button.press()
        repeat(100) {
            source.state = ReactiveState.notReady
            source.state = ReactiveState(it)
        }
        assertEquals(1, button.loadingAgain.size)
        button.press()
        assertEquals(0, button.loadingAgain.size)
        button.cancel()
    }

    @Test fun aContextForgetsWhatReloadedForItsLaunchedReads() = runTest {
        val source = RawReactive(ReactiveState(1))
        val read: suspend () -> Unit = { source() }
        testContext {
            val context = reactive { launch { read() } }
            repeat(100) {
                source.state = ReactiveState.notReady
                source.state = ReactiveState(it)
            }
            assertEquals(0, context.loadingAgain.size)
        }
    }

    @Test fun aRunThatOnlyLooksWhetherAValueIsReadyHearsOfItAfterOneThatWaitedForIt() = runTest {
        val slow = LateInitSignal<Int>()
        val wait = Signal(true)
        val seen = mutableListOf<Boolean>()
        testContext {
            reactiveSuspending {
                if (wait()) slow()
                seen += slow.state { it.ready }
            }
            wait.value = false
            slow.value = 5
            assertEquals(listOf(false, true), seen)
        }
    }

    @Test fun aValueWhoseErrorIsReadFirstRerunsASuspendingContext() = runTest {
        val source = Signal(1)
        val seen = mutableListOf<Int>()
        testContext {
            reactiveSuspending { if (source.exception() == null) seen += source() }
            source.value = 2
            assertEquals(listOf(1, 2), seen)
        }
    }

    @Test fun aValueLookedAtInTwoWaysRerunsASuspendingContext() = runTest {
        val source = Signal(1)
        val seen = mutableListOf<Boolean>()
        testContext {
            reactiveSuspending { seen += source.state { it.raw > 10 } or source.state { it.raw % 2 == 0 } }
            source.value = 2
            assertEquals(listOf(false, true), seen)
        }
    }

    @Test fun aValueWhoseErrorIsReadFirstRerunsAContext() = runTest {
        val source = Signal(1)
        val seen = mutableListOf<Int>()
        testContext {
            reactive { if (source.state { it.exception } == null) seen += source() }
            source.value = 2
            assertEquals(listOf(1, 2), seen)
        }
    }

    @Test fun aContextLookingAtAnErrorHearsOfItGoingAway() = runTest {
        val source = RawReactive<Int>(ReactiveState.exception(IllegalStateException("down")))
        val seen = mutableListOf<Int>()
        testContext {
            reactive { if (source.state { it.exception } == null) seen += source() }
            source.state = ReactiveState(2)
            assertEquals(listOf(2), seen)
        }
    }

    @Test fun aValueLookedAtInTwoWaysRerunsAContext() = runTest {
        val source = Signal(1)
        val seen = mutableListOf<Boolean>()
        testContext {
            reactive { seen += source.state { it.raw > 10 } or source.state { it.raw % 2 == 0 } }
            source.value = 2
            assertEquals(listOf(false, true), seen)
        }
    }

    @Test fun aRunReplacedWhileItStartsDoesNotGoBackToLoading() = runTest {
        val count = Signal(1)
        val result = rememberSuspending(Dispatchers.Unconfined) {
            val current = count()
            if (current < 3) {
                count.value = current + 1
                delay(1.milliseconds)
            }
            current
        }
        val release = result.addListener { }
        assertEquals(3, result.state.getOrNull())
        release()
    }
}
