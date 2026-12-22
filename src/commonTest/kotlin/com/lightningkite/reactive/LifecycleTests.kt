package com.lightningkite.reactive

import com.lightningkite.reactive.context.awaitOnce
import com.lightningkite.reactive.context.invoke
import com.lightningkite.reactive.core.Draft
import com.lightningkite.reactive.core.LateInitSignal
import com.lightningkite.reactive.core.MutableRemember
import com.lightningkite.reactive.core.MutableRememberSuspending
import com.lightningkite.reactive.core.ReactiveState
import com.lightningkite.reactive.core.ReactiveWithMutableValue
import com.lightningkite.reactive.core.Signal
import com.lightningkite.reactive.extensions.value
import com.lightningkite.reactive.lensing.lensByElementAssumingSetNeverManipulates
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LifecycleTests {
    private fun startsOverWhenListenedToAgain(source: LateInitSignal<String>, remembered: ReactiveWithMutableValue<String>) {
        source.value = "first"
        val release = remembered.addListener { }
        assertEquals(ReactiveState("first"), remembered.state)
        release()

        source.unset()
        val releaseAgain = remembered.addListener { }
        assertFalse(remembered.state.ready)

        source.value = "second"
        assertEquals(ReactiveState("second"), remembered.state)
        source.unset()
        assertEquals(ReactiveState("second"), remembered.state)
        releaseAgain()
    }

    @Test fun mutableRememberStartsOverWhenListenedToAgain() {
        val source = LateInitSignal<String>()
        startsOverWhenListenedToAgain(
            source,
            MutableRemember(useLastWhileLoading = true, coroutineContext = Dispatchers.Unconfined) { source() }
        )
    }

    @Test fun mutableRememberSuspendingStartsOverWhenListenedToAgain() {
        val source = LateInitSignal<String>()
        startsOverWhenListenedToAgain(
            source,
            MutableRememberSuspending(useLastWhileLoading = true, coroutineContext = Dispatchers.Unconfined) { source() }
        )
    }

    @Test fun setValueIsKeptWithoutListeners() {
        val source = Signal("calculated")
        val remembered = MutableRemember(useLastWhileLoading = true, coroutineContext = Dispatchers.Unconfined) { source() }
        val release = remembered.addListener { }
        remembered.value = "set"
        release()
        assertEquals(ReactiveState("set"), remembered.state)
    }

    @Test fun draftAwaitsCurrentValue() = runTest {
        val source = LateInitSignal<String>()
        source.value = "first"
        val draft = Draft { source() }
        assertEquals("first", draft.awaitOnce())

        source.unset()
        val awaited = async(start = CoroutineStart.UNDISPATCHED) { draft.awaitOnce() }
        source.value = "second"
        assertEquals("second", awaited.await())
    }

    @Test fun elementScopesEndWithTheLastListener() {
        val jobs = ArrayList<Job>()
        val elements = Signal(listOf("a")).lensByElementAssumingSetNeverManipulates { element ->
            jobs += launch(Dispatchers.Unconfined) { awaitCancellation() }
            element
        }

        val release = elements.addListener { }
        assertTrue(jobs.last().isActive)
        release()
        assertTrue(jobs.none { it.isActive })

        val releaseAgain = elements.addListener { }
        assertTrue(jobs.last().isActive)
        releaseAgain()
    }
}
