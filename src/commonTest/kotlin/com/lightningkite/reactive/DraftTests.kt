package com.lightningkite.reactive

import com.lightningkite.reactive.context.awaitOnce
import com.lightningkite.reactive.context.invoke
import com.lightningkite.reactive.context.reactive
import com.lightningkite.reactive.core.Draft
import com.lightningkite.reactive.core.MutableReactive
import com.lightningkite.reactive.core.ReactiveState
import com.lightningkite.reactive.core.Signal
import com.lightningkite.reactive.extensions.interceptWrite
import com.lightningkite.reactive.extensions.value
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class DraftTests {
    private val saved = Signal("a")
    private var saveTakes: Duration = 100.milliseconds
    private var fails = false
    private val slow: MutableReactive<String> = saved.interceptWrite {
        val failing = fails
        delay(saveTakes)
        if (failing) throw IllegalStateException("down")
        value = it
    }

    @Test fun textTypedDuringASaveIsKept() = runTest {
        val draft = Draft(slow)
        testContext {
            reactive { draft() }
            draft.value = "ab"
            val publish = async { draft.publish() }
            delay(50.milliseconds)
            draft.value = "abc"

            assertEquals("ab", publish.await())
            assertEquals("abc", draft.awaitOnce())
            assertTrue(draft.changesMade.awaitOnce())

            assertEquals("abc", draft.publish())
            assertEquals("abc", saved.value)
            assertFalse(draft.changesMade.awaitOnce())
        }
    }

    @Test fun typingBackToTheOldTextDuringASaveIsKept() = runTest {
        val draft = Draft(slow)
        draft.value = "ab"
        val publish = async { draft.publish() }
        delay(50.milliseconds)
        draft.value = "a"
        publish.await()

        assertEquals("a", draft.awaitOnce())
        draft.publish()
        assertEquals("a", saved.value)
    }

    @Test fun aFailedSaveKeepsWhatWasTypedBeforeAndDuringIt() = runTest {
        val draft = Draft(slow)
        draft.value = "ab"
        fails = true
        val publish = async { runCatching { draft.publish() } }
        delay(50.milliseconds)
        assertEquals("ab", draft.awaitOnce())
        draft.value = "abc"
        assertTrue(publish.await().isFailure)
        assertEquals("abc", draft.awaitOnce())
    }

    @Test fun savingAgainDuringASlowSaveEndsOnTheNewerText() = runTest {
        val draft = Draft(slow)
        draft.value = "ab"
        saveTakes = 500.milliseconds
        val older = async { draft.publish() }
        delay(50.milliseconds)
        saveTakes = 100.milliseconds
        draft.value = "abc"
        val newer = async { draft.publish() }
        older.await()
        newer.await()

        assertEquals("abc", saved.value)
        assertEquals("abc", draft.awaitOnce())
    }

    @Test fun cancellingDuringASaveShowsWhatWasSaved() = runTest {
        val draft = Draft(slow)
        testContext {
            reactive { draft() }
            draft.value = "ab"
            val publish = async { draft.publish() }
            delay(50.milliseconds)
            draft.cancel()
            assertEquals("a", draft.awaitOnce())
            publish.await()
            assertEquals("ab", draft.awaitOnce())
        }
    }

    @Test fun cancellingTextTypedBeforeListeningShowsWhatWasSaved() {
        val draft = Draft(saved)
        draft.value = "ab"
        testContext {
            reactive { draft() }
            draft.cancel()
            assertEquals(ReactiveState("a"), draft.state)
        }
    }

    @Test fun savingTextTypedBeforeListeningCanBeRepeated() = runTest {
        val draft = Draft(saved)
        draft.value = "ab"
        testContext {
            reactive { draft() }
            assertEquals("ab", withTimeout(1.seconds) { draft.publish() })
            assertEquals("ab", withTimeout(1.seconds) { draft.publish() })
            assertEquals(ReactiveState("ab"), draft.state)
        }
    }
}
