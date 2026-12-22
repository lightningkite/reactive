@file:Suppress("DEPRECATION") // tests deliberately use the "Absolutely Sure" ReactiveState.get() shorthand

package com.lightningkite.reactive

import com.lightningkite.reactive.context.ReactiveContext
import com.lightningkite.reactive.context.ReactiveContextSuspending
import com.lightningkite.reactive.context.await
import com.lightningkite.reactive.context.invoke
import com.lightningkite.reactive.context.onRemove
import com.lightningkite.reactive.context.reactive
import com.lightningkite.reactive.context.reactiveSuspending
import com.lightningkite.reactive.context.rerunOn
import com.lightningkite.reactive.core.ReactiveState
import com.lightningkite.reactive.core.reactiveState
import com.lightningkite.reactive.extensions.value
import com.lightningkite.reactive.extensions.waitForNotNull
import com.lightningkite.reactive.core.BaseReactive
import com.lightningkite.reactive.core.BasicListenable
import com.lightningkite.reactive.core.LateInitSignal
import com.lightningkite.reactive.core.Signal
import com.lightningkite.reactive.core.Release
import com.lightningkite.reactive.core.rememberSuspending
import com.lightningkite.reactive.extensions.invoke
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ReactivitySuspendingTests {

    @Test fun invokeAdapter() {
        testContext {
            val value = Signal(1)
            val runner: ReactiveContext.()->Int = {
                value()
            }
            var read = -1
            load {
                read = runner()
            }
            assertEquals(read, value.value)
        }
    }
    @Test fun invokeAdapterSlow() {
        testContext {
            val value = LateInitSignal<Int>()
            val runner: ReactiveContext.()->Int = {
                value()
            }
            var read = -1
            load {
                read = runner()
            }
            assertEquals(read, -1)
            value.value = 1
            assertEquals(read, value.state.get())
        }
    }

    @Test
    fun waitingTest() {
        val basicSignal = Signal<Int?>(null)
        val emissions = ArrayList<Int>()
        testContext {
            reactiveSuspending {
                emissions.add(basicSignal.waitForNotNull.await())
            }
            repeat(10) {
                println("Set to null")
                basicSignal.value = null
                println("Set to $it")
                basicSignal.value = it
            }
            println("Emissions: $emissions")
        }
        assertEquals((0..9).toList(), emissions)
    }

    @Test fun baselineScope() {
        testContext {
            val a = Signal(0)
            var received = -1
            reactiveSuspending {
                received = a()
            }
            assertEquals(a.value, received)
            a.value++
            assertEquals(a.value, received)
            a.value++
            assertEquals(a.value, received)
            a.value++
            assertEquals(a.value, received)
        }
    }

    @Test fun launchReadableAwait() {
        testContext {
            val a = LateInitSignal<Int>()
            var received = -1
            onRemove { println("Shutting down...") }
            load {
                println("Started...")
                received = a.await()
            }
            println("Setting...")
            a.value = 42
            assertEquals(a.state.get(), received)
        }
    }

    @Test fun sharedShutdownTest() {
        val dependency = BasicListenable()

        var onRemoveCalled = 0
        var scopeCalled = 0
        val shared = rememberSuspending(Dispatchers.Unconfined) {
            rerunOn(dependency)
            scopeCalled++
            onRemove { onRemoveCalled++ }
            42
        }
        assertEquals(0, scopeCalled)
        assertEquals(0, onRemoveCalled)
        val removeListener = shared.addListener {  }
        assertEquals(1, scopeCalled)
        assertEquals(0, onRemoveCalled)
        removeListener()
        assertEquals(1, scopeCalled)
        assertEquals(1, onRemoveCalled)
    }

    @Test fun basicer() {
        val a = Signal(1)
        val b = Signal(2)

        testContext {
            reactiveSuspending {
                println("Got ${a.await() + b.await()}")
            }
        }
        println("Done.")
    }

    @Test fun basics() {
        val a = Signal(1)
        val b = rememberSuspending(Dispatchers.Unconfined) { println("CALC a"); a.await() }
//        val c = sharedSuspending(Dispatchers.Unconfined) { println("CALC b"); b.await() }
        var hits = 0

        testContext {
            reactiveSuspending(action = {
                println("#1 Got ${b.await()}")
                hits++
            })
            reactiveSuspending(action = {
                println("#2 Got ${b.await()}")
                hits++
            })
            assertEquals(2, hits)
            a.value = 2
            assertEquals(4, hits)
        }
        println("Done.")
    }

    @Test fun lateinit() {
        val a = LateInitSignal<Int>()
        var hits = 0

        testContext {
            load {
                println("launch ${a.await()}")
                hits++
            }
            reactiveSuspending {
                println("scope ${a.await()}")
                hits++
            }

            assertEquals(0, hits)
            a.value = 1
            assertEquals(2, hits)
            a.value = 2
            assertEquals(3, hits)
        }
        println("Done.")
    }

    @Test fun sharedTest() {
        val a = Signal(1)
        val b = Signal(2)
        var cInvocations = 0
        val c = rememberSuspending(Dispatchers.Unconfined) { cInvocations++; println("cInvocations: $cInvocations"); a.await() + b.await() }
        println("$c: c")
        var dInvocations = 0
        val d = rememberSuspending(Dispatchers.Unconfined) { dInvocations++; println("dInvocations: $dInvocations"); c.await() + c.await() }
        println("$d: d")
        var eInvocations = 0
        val e = rememberSuspending(Dispatchers.Unconfined) { eInvocations++; println("eInvocations: $eInvocations"); d.await() / 2 }
        println("$e: e")

        testContext {
            reactiveSuspending {
                e.await()
            }
            assertEquals(1, cInvocations)
            assertEquals(1, dInvocations)
            assertEquals(1, eInvocations)
            println("a.value = 3")
            a.value = 3
            assertEquals(2, cInvocations)
            assertEquals(2, dInvocations)
            assertEquals(2, eInvocations)
            println("b.value = 4")
            b.value = 4
            assertEquals(3, cInvocations)
            assertEquals(3, dInvocations)
            assertEquals(3, eInvocations)
        }
        println("Done.")
    }

    @Test fun sharedTest2() {
        val a = Signal(1)
        val b = Signal(2)
        var cInvocations = 0
        val c = rememberSuspending(Dispatchers.Unconfined) { cInvocations++; println("cInvocations: $cInvocations"); a.await() + b.await() }
        println("$c: c")
        var dInvocations = 0
        val d = rememberSuspending(Dispatchers.Unconfined) { dInvocations++; println("dInvocations: $dInvocations"); c.await() + b.await() }
        println("$d: d")
        var eInvocations = 0
        val e = rememberSuspending(Dispatchers.Unconfined) { eInvocations++; println("eInvocations: $eInvocations"); d.await() / 2 }
        println("$e: e")

        testContext {
            reactiveSuspending {
                e.await()
            }
            assertEquals(1, cInvocations)
            assertEquals(1, dInvocations)
            assertEquals(1, eInvocations)
            println("a.value = 3")
            a.value = 3
            assertEquals(2, cInvocations)
            assertEquals(2, dInvocations)
            assertEquals(2, eInvocations)
            println("b.value = 4")
            b.value = 4
            assertEquals(3, cInvocations)
            assertTrue(4 >= dInvocations)
            assertTrue(4 >= eInvocations)
        }
    }

    @Test fun sharedTest3() {
        val a = VirtualDelay { 1 }
        val c = rememberSuspending(Dispatchers.Unconfined) { a.await() }
        val d = rememberSuspending(Dispatchers.Unconfined) { c.await() }
        testContext {
            load { println("launch got " + d.await()) }
            reactiveSuspending { println("reactiveScope got " + d.await()) }
            println("Ready... GO!")
            a.go()
        }
    }

    @Test fun sharedTest4() {
        val property = LateInitSignal<LateInitSignal<Int>>()
        val shared = rememberSuspending(Dispatchers.Unconfined) { property.await().await() }
        var completions = 0
        testContext {
            reactiveSuspending { println("reactiveScope got " + shared.await()); completions++ }
            load { println("launch got " + shared.await()); completions++ }
            println("Ready... GO!")
            val lp2 = LateInitSignal<Int>()
            property.value = lp2
            lp2.value = 1
        }
        assertEquals(completions, 2)
    }

    @Test fun sharedTest5() {
        val property = LateInitSignal<Int>()
        val shared = rememberSuspending(Dispatchers.Unconfined) { property.await() }
        var completions = 0
        testContext {
            load { println("launchA got " + shared.await()); completions++ }
            load { println("launchB got " + shared.await()); completions++ }
            println("Ready... GO!")
            property.value = 1
        }
        assertEquals(completions, 2)
    }

    @Test fun websocketLikeTest() {
        val source = LateInitSignal<LateInitSignal<String>>()
        val socket = rememberSuspending(Dispatchers.Unconfined) { source.await() }
        val sublistener = rememberSuspending(Dispatchers.Unconfined) { socket.await().await() }
        testContext {
            reactiveSuspending { println(sublistener.await()) }
            println("Ready")
            val s2 = LateInitSignal<String>()
            source.value = s2
            s2.value = "A"
            s2.value = "B"
            s2.value = "C"
        }
    }

    @Test fun scopeSkippedIfLoading() {
        val source = LateInitSignal<Int>()
        var starts = 0
        var hits = 0
        testContext {
            reactiveSuspending {
                starts++
                source()
                hits++
            }
            assertEquals(1, starts)
            assertEquals(0, hits)
            source.value = 1
            assertEquals(1, starts)
            assertEquals(1, hits)
            source.unset()
            assertEquals(1, starts)
            assertEquals(1, hits)
            source.value = 2
            assertEquals(2, starts)
            assertEquals(2, hits)
        }
    }

    @Test fun bindTest() {
        val master = LateInitSignal<Int>()
        val secondary = Signal<Int>(0)
        testContext {
            reactiveSuspending { println("master: ${master()}") }
            reactiveSuspending { println("secondary: ${secondary()}") }
            secondary bind master
            secondary.value = 1
            master.value = 5

        }
    }

    @Test fun dumbtest() {
        val listItem = LateInitSignal<Int>()
        val selected = Signal<Int>(0)
        testContext {
            reactiveSuspending { println(listItem() == selected()) }
            listItem.value = 1
        }
    }

    @Test fun exceptionReruns() {
        class PublicReactive: BaseReactive<Int>() {
            override var state: ReactiveState<Int>
                get() = super.state
                public set(value) { super.state = value }

            override fun addListener(listener: () -> Unit): Release {
                val r = super.addListener(listener)
                return {
                    r()
                }
            }
        }
        val exceptional = PublicReactive()
        testContext {
            var starts = 0
            var completes = 0
            reactiveSuspending(action =  {
                starts++
                exceptional()
                completes++
            })

            assertEquals(1, starts)
            assertEquals(0, completes)
            exceptional.state = ReactiveState.exception(Exception())
            assertIs<Exception>(expectException())
            assertEquals(1, starts)
            assertEquals(0, completes)
            exceptional.state = ReactiveState(1)
            assertEquals(2, starts)
            assertEquals(1, completes)
        }
    }

    @Test
    fun innerScopeIsCancelledOnRefresh() {
        testContext {
            var cancelled = 0
            val dependency = Signal(0)
            reactiveSuspending {
                dependency()
                onRemove { cancelled += 1 }
            }
            assertEquals(0, cancelled)
            dependency.value += 1
            assertEquals(1, cancelled)
            dependency.value += 1
            assertEquals(2, cancelled)
        }
    }

    @Test
    fun reactiveStateRethrowsCancellationInsteadOfSwallowingIt() {
        // reactiveState must propagate CancellationException rather than converting it to
        // notReady - swallowing it would let a cancelled suspending calculation resume past its
        // suspension point and write state / clean up dependencies for a run that should be dead.
        assertFailsWith<CancellationException> {
            reactiveState<Unit> { throw CancellationException("cancelled") }
        }
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun cancelledSuspendDoesNotWriteStaleStateAfterRerun() = runTest {
        val trigger = Signal(0)
        var completions = 0
        val ctx = ReactiveContextSuspending(this) {
            val t = trigger()
            if (t == 0) delay(100) // first run suspends here; gets cancelled before it elapses
            completions++
        }
        ctx.startCalculation()
        runCurrent()
        assertEquals(0, completions, "first run should still be suspended in delay()")

        // Cancels the still-suspended first run and starts a second run that doesn't delay.
        trigger.value = 1
        runCurrent()
        assertEquals(1, completions, "only the fresh second run should have completed")

        // Let the first run's delay() elapse, as if nothing had cancelled it. If cancellation
        // were swallowed instead of rethrown, the dead first run would resume here and write
        // stale state (completions incrementing a second time).
        advanceTimeBy(200)
        runCurrent()
        assertEquals(1, completions, "the cancelled first run must not resume and complete")

        ctx.cancel()
    }

    @Test
    fun nestedScopesWorks() {
        testContext {
            var outerCancelled = 0
            var innerCancelled = 0
            val nestedDependency = Signal(Signal(0))

            reactiveSuspending {
                val inner = nestedDependency()
                reactiveSuspending {
                    inner()
                    onRemove { innerCancelled += 1 }
                }
                onRemove { outerCancelled += 1 }
            }

            assertEquals(0, outerCancelled)
            assertEquals(0, innerCancelled)

            nestedDependency.value.value = 1

            assertEquals(0, outerCancelled)
            assertEquals(1, innerCancelled)

            nestedDependency.value.value = 2

            assertEquals(0, outerCancelled)
            assertEquals(2, innerCancelled)

            nestedDependency.value = Signal(0)

            assertEquals(1, outerCancelled)
            assertEquals(3, innerCancelled)

            nestedDependency.value.value = 1

            assertEquals(1, outerCancelled)
            assertEquals(4, innerCancelled)

            nestedDependency.value.value = 2

            assertEquals(1, outerCancelled)
            assertEquals(5, innerCancelled)
        }
    }

    @Test
    fun readingStateWithoutListenersDoesNotCalculate() {
        val source = LateInitSignal<Int>()
        var computeCount = 0
        val r = rememberSuspending {
            computeCount++
            source()
        }

        assertEquals(0, source.listenerCount, "precondition: no listeners before reading state")

        // Reading state repeatedly must neither calculate nor subscribe: a calculation that waits
        // on a not-ready source would hold a subscription open for as long as it waits.
        assertEquals(ReactiveState.notActive, r.state)
        assertEquals(ReactiveState.notActive, r.state)
        assertEquals(0, computeCount, "reading state must not calculate")
        assertEquals(0, source.listenerCount, "reading state must not subscribe to sources")

        val release = r.addListener { }
        assertEquals(1, source.listenerCount, "activating subscribes")
        source.value = 3
        assertEquals(3, r.state.get())
        release()
        assertEquals(0, source.listenerCount, "deactivating releases the subscription")
        assertEquals(ReactiveState.notActive, r.state, "a dormant Remember must not report its last value")
    }

    @Test
    fun nestedContextCancelledByItsOwnDependencyStaysCancelled() {
        testContext {
            val shared = Signal(0)
            var innerRuns = 0
            reactiveSuspending {
                shared()
                reactiveSuspending {
                    shared()
                    innerRuns++
                }
            }

            // The outer context hears each change first and replaces the inner one, whose listener
            // is still due to be called for that same change.
            repeat(5) {
                innerRuns = 0
                shared.value++
                assertEquals(1, innerRuns, "only the replacement should run")
                assertEquals(2, shared.listenerCount, "the replaced context should not listen again")
            }
        }
    }

    @Test
    fun contextCancelledWhileCalculatingKeepsNoDependencies() {
        testContext {
            val showInner = Signal(true)
            val hide = Signal(false)
            val readAfterCancel = Signal(0)
            val readByNested = Signal(0)
            reactiveSuspending {
                if (showInner()) reactiveSuspending {
                    if (hide()) {
                        showInner.value = false
                        readAfterCancel()
                        reactiveSuspending { readByNested() }
                    }
                }
            }

            hide.value = true

            assertEquals(1, showInner.listenerCount)
            assertEquals(0, hide.listenerCount)
            assertEquals(0, readAfterCancel.listenerCount)
            assertEquals(0, readByNested.listenerCount)
        }
    }
}
