package com.lightningkite.reactive

import com.lightningkite.reactive.context.await
import com.lightningkite.reactive.context.onRemove
import com.lightningkite.reactive.context.reactive
import com.lightningkite.reactive.core.*
import com.lightningkite.reactive.extensions.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

class RememberTests {
    @Test
    fun sharedPassesNulls() {
        val a = LateInitSignal<Int?>()
        val b = remember { a() }
        var hits = 0
        testContext {
            reactive(action = {
                            b()
                            hits++
                        })
            assertEquals(0, hits)
            a.value = null
            assertEquals(1, hits)
            a.value = 1
            assertEquals(2, hits)
        }
    }

    @Test
    fun sharedDoesNotEmitSameValue() {
        val a = LateInitSignal<Int?>()
        val b = remember {
            println("remember running")
            val result = a()
            println("remember finished")
            result
        }
        var hits = 0
        testContext {
//            a.addListener { println("Listener") }.also(::onRemove)
            this@testContext.reactive(action = {
                println("running")
                b()
                hits++
            })
            println("first")
            assertEquals(0, hits)
            println("setting null")
            a.value = null
            assertEquals(1, hits)
            println("setting null again")
            a.value = null
            assertEquals(1, hits)
        }
    }

    @Test
    fun sharedTerminatesWhenNoOneIsListening() {
        var onRemoveCalled = 0
        var scopeCalled = 0
        var dependency = BasicListenable()
        val shared = remember {
            rerunOn(dependency) // without dependency cancels immediately
            scopeCalled++
            onRemove { onRemoveCalled++ }
            42
        }
        assertEquals(0, scopeCalled)
        assertEquals(0, onRemoveCalled)
        val removeListener = shared.addListener { }
        assertEquals(1, scopeCalled)
        assertEquals(0, onRemoveCalled)
        removeListener()
        assertEquals(1, scopeCalled)
        assertEquals(1, onRemoveCalled)
    }

    @Test
    fun sharedTerminatesWhenNoOneIsListeningCancelDeps() {
        var onRemoveCalled = 0
        var scopeCalled = 0
        var dependencyListeners = 0
        val listener = object : Listenable {
            override fun addListener(listener: () -> Unit): Release {
                dependencyListeners++
                return { dependencyListeners-- }
            }
        }
        val shared = remember {
            rerunOn(listener)
            scopeCalled++
            onRemove { onRemoveCalled++ }
            42
        }
        assertEquals(0, scopeCalled)
        assertEquals(0, onRemoveCalled)
        assertEquals(0, dependencyListeners)
        var removeListener = shared.addListener { }
        assertEquals(1, dependencyListeners)
        assertEquals(1, scopeCalled)
        assertEquals(0, onRemoveCalled)
        removeListener()
        assertEquals(0, dependencyListeners)
        assertEquals(1, scopeCalled)
        assertEquals(1, onRemoveCalled)
        removeListener = shared.addListener { }
        assertEquals(1, dependencyListeners)
        assertEquals(2, scopeCalled)
        assertEquals(1, onRemoveCalled)
        removeListener()
        assertEquals(0, dependencyListeners)
        assertEquals(2, scopeCalled)
        assertEquals(2, onRemoveCalled)
    }

    @Test
    fun sharedSharesCalculations() {
        var hits = 0
        val basicSignal = Signal(1)
        val a = remember {
            hits++
            basicSignal()
        }
        testContext {
            reactive(action = { a() })
            load {
                a.await()
            }
            reactive(action = { a() })
            assertEquals(1, hits)

            basicSignal.value = 2
            assertEquals(2, hits)
        }

        // Shouldn't be listening anymore, so it does not trigger a hit
        basicSignal.value = 3
        assertEquals(2, hits)

        testContext {
            reactive(action = { a() })
            load {
                a.await()
            }
            reactive(action = { a() })
        }
        assertEquals(3, hits)
    }

    @Test
    fun sharedReloads() {
        val late = LateInitSignal<Int>()
        var starts = 0
        var hits = 0
        val a = remember {
            starts++
            val r = late()
            hits++
            r
        }
        testContext {
            late.addListener {}
            a.addListener {}

            late.value = 1
            assertEquals(ReactiveState(1), a.state)

            late.unset()
            assertEquals(ReactiveState.notReady, a.state)

            late.value = 2
            assertEquals(ReactiveState(2), a.state)
        }
    }

    @Test
    fun canDelayDeactivation() {
        val signal = Signal(0)
        var hits = 0
        val remember = Remember(deactivationDelay = 100.milliseconds) { hits++; signal() }
        runTest {
            launch(Dispatchers.Default) {
                assertEquals(0, hits)
                var remover = remember.addListener { }
                assertEquals(1, hits)
                // remove the listener, should delay before shutting down
                remover()
                assertEquals(1, hits)
                remover = remember.addListener { }
                assertEquals(1, hits)

                // should still shut down after deactivationDelay
                val job = launch {
                    remover()
                    println("TEST: Launch delay starting")
                    delay(101.milliseconds)
                    println("TEST: Launch continuing")
                    remover = remember.addListener { }
                    assertEquals(2, hits)
                    remover()
                }
                job.join()
            }
        }
    }

    @Test
    fun rememberDroppedByItsOwnCalculationReportsNotActive() {
        testContext {
            val useIt = Signal(true)
            val drop = Signal(false)
            val remembered = remember {
                if (drop()) useIt.value = false
                1
            }
            reactive { if (useIt()) remembered() }

            drop.value = true

            assertEquals(ReactiveState.notActive, remembered.state)
        }
    }
}
