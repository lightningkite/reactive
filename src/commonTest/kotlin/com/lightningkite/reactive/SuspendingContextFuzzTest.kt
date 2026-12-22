package com.lightningkite.reactive

import com.lightningkite.reactive.context.ReactiveContextSuspending
import com.lightningkite.reactive.context.await
import com.lightningkite.reactive.core.RawReactive
import com.lightningkite.reactive.core.ReactiveState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Suspending contexts whose dependencies change, fail and load at random moments of a run.
 *
 * Once things settle, a context must hold what a run over the current values gives.
 */
class SuspendingContextFuzzTest {
    @Suppress("DEPRECATION")
    private suspend fun TestScope.run(seed: Int, dispatcher: CoroutineDispatcher) {
        val random = Random(seed)
        val sources = List(4) { RawReactive<Int>() }
        val history = ArrayList<String>()
        var runs = 0

        // The first says which of the others are read, and how.
        val readTogether = random.nextBoolean()
        val calculation: suspend CoroutineScope.() -> List<Int> = {
            runs++
            val first = sources[0].await()
            if (random.nextBoolean()) delay(random.nextInt(30).milliseconds)
            val second = sources[1 + first % 2]
            val rest = if (readTogether) coroutineScope {
                listOf(async { second.await() }, async { sources[3].await() }, async { second.await() }).awaitAll()
            } else {
                val value = second.await()
                if (random.nextInt(3) == 0) withContext(NonCancellable) { delay(random.nextInt(30).milliseconds) }
                listOf(value, sources[3].await(), second.await())
            }
            if (random.nextBoolean()) delay(random.nextInt(30).milliseconds)
            listOf(first) + rest
        }
        fun expected(): ReactiveState<List<Int>> {
            val first = sources[0].state
            val second = first.getOrNull()?.let { sources[1 + it % 2].state }
            val needed = listOf(first, second ?: first, sources[3].state, second ?: first)
            // Which of a failure and something loading is met first depends on how they are read.
            return if (needed.all { it.success }) ReactiveState(needed.map { it.getOrNull()!! }) else ReactiveState.notReady
        }

        val useLastWhileLoading = seed % 2 == 1
        val context = ReactiveContextSuspending(backgroundScope + dispatcher, useLastWhileLoading, action = calculation)
        context.startCalculation()
        repeat(60) { n ->
            val index = random.nextInt(sources.size)
            val state = when (random.nextInt(6)) {
                0 -> ReactiveState.notReady
                1 -> ReactiveState.exception(IllegalStateException("$n"))
                else -> ReactiveState(random.nextInt(4))
            }
            history += "$index: $state"
            sources[index].state = state
            when (random.nextInt(4)) {
                0 -> delay(random.nextInt(40).milliseconds)
                1 -> {
                    delay(1.seconds)
                    history += "settled"
                    val shown = context.state
                    val expected = expected()
                    if (expected.success || !useLastWhileLoading)
                        assertEquals(expected, if (shown.success) shown else ReactiveState.notReady, "Seed $seed\n" + history.joinToString("\n"))
                }
            }
        }

        context.cancel()
        delay(1.seconds)
        runs = 0
        sources.forEach { it.state = ReactiveState(10) }
        delay(1.seconds)
        assertEquals(0, runs, "Seed $seed ran after it was cancelled")
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun undispatched() = runTest { repeat(500) { run(it, UnconfinedTestDispatcher(testScheduler)) } }

    @Test fun dispatched() = runTest { repeat(500) { run(it, StandardTestDispatcher(testScheduler)) } }
}
