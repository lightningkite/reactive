@file:OptIn(InternalReactiveApi::class, ExperimentalCoroutinesApi::class)

package com.lightningkite.reactive

import com.lightningkite.reactive.context.await
import com.lightningkite.reactive.context.awaitOnce
import com.lightningkite.reactive.context.invoke
import com.lightningkite.reactive.context.reactive
import com.lightningkite.reactive.core.*
import com.lightningkite.reactive.extensions.value
import com.lightningkite.reactive.lensing.lens
import kotlinx.coroutines.*
import kotlin.test.*

/** Pages that a server renders each have a [RenderThread], and state of their own. */
class PageBoundTest {
    private fun <T> onAPage(block: suspend CoroutineScope.(RenderThread) -> T): T =
        RenderThread().use { page -> runBlocking { withContext(page) { block(page) } } }

    private val uses = mapOf<String, (Signal<Int>) -> Unit>(
        "reading" to { it.value },
        "reading the state" to { it.state },
        "writing" to { it.value = 5 },
        "writing the same" to { it.value = 1 },
        "listening" to { it.addListener { } },
        "a lens" to { it.lens { it + 1 }.value },
    )

    @Test
    fun aPageCantUseStateFromOutside() {
        val outside = Signal(1)
        uses.forEach { (name, use) ->
            onAPage { page ->
                val failure = assertFailsWith<IllegalStateException>(name) { use(outside) }
                assertContains(failure.message!!, "outside any page")
                assertSame(failure, page.misuse.getCompletionExceptionOrNull())
            }
        }
        assertEquals(1, outside.value)
        assertEquals(0, outside.listenerCount)
    }

    @Test
    fun aPageCantUseStateOfAnother() {
        val lazilyMade by lazy { Signal(1) }
        onAPage { page ->
            uses.values.forEach { it(lazilyMade) }
            assertFalse(page.misuse.isCompleted)
        }
        uses.forEach { (name, use) ->
            onAPage {
                val failure = assertFailsWith<IllegalStateException>(name) { use(lazilyMade) }
                assertContains(failure.message!!, "another page")
            }
        }
    }

    @Test
    fun aPageCantUseAnyKindOfSharedState() {
        val source = Signal(1)
        val shared = listOf<Reactive<*>>(
            remember { 1 }, rememberSuspending { 1 }, mutableRemember { 1 }.also { it.value = 2 }, mutableRememberSuspending { 1 }.also { it.value = 2 },
            source.lens { it }, remember { 1 }.lens { it }, LateInitSignal<Int>(), RawReactive<Int>(),
            ReactiveMutableList(1), ReactiveMutableSet<Int>(), ReactiveMutableMap<Int, Int>(),
            reactiveProcess<Int>(CoroutineScope(Dispatchers.Default)) { },
        )
        shared.forEach { state ->
            onAPage {
                assertFailsWith<IllegalStateException>("listening to a ${state::class}") { state.addListener { } }
                assertFailsWith<IllegalStateException>("reading a ${state::class}") { state.state }
            }
        }
        onAPage { assertEquals(1, Constant(1).awaitOnce()) }
    }

    /** Such as an element, which shows that its content failed. */
    @Test
    fun aMisuseThatIsCaughtIsKnown() {
        val outside = Signal(1)
        onAPage { page ->
            val shown = reactive { outside() }
            assertNotNull(shown.state.exception)
            assertSame<Throwable?>(shown.state.exception, page.misuse.getCompletionExceptionOrNull())
            shown.cancel()
        }
    }

    @Test
    fun otherThreadsCantUseThePagesState() = onAPage { page ->
        val own = Signal(1)
        val failure = assertFailsWith<IllegalStateException> { withContext(Dispatchers.Default) { own.value } }
        assertContains(failure.message!!, "another dispatcher")
        assertTrue(page.misuse.isCompleted)
        assertEquals(1, own.value)
    }

    @Test
    fun allOfAPagesWorkIsOnItsThread() = onAPage { page ->
        val number = Signal(1)
        val doubled = remember { number() * 2 }
        val slow = rememberSuspending { delay(1); number.await() * 3 }
        val fromAppScope = LateInitSignal<String>()
        AppScope.launch { delay(1); fromAppScope.value = "arrived" }
        assertEquals("arrived", fromAppScope.awaitOnce())
        assertEquals(2, doubled.awaitOnce())
        assertEquals(3, slow.awaitOnce())
        var shown = 0
        val binding = reactive { shown = doubled() }
        number.value = 5
        assertEquals(10, shown)
        binding.cancel()
        assertFalse(page.misuse.isCompleted)
    }

    @Test
    fun appScopeWorkEndsWithThePage() {
        lateinit var isWorking: Signal<Boolean>
        val work = onAPage {
            isWorking = Signal(true)
            AppScope.launch { try { while (true) delay(1) } finally { isWorking.value = false } }
        }
        runBlocking { withTimeout(5_000) { work.join() } }
        assertTrue(work.isCancelled)
        assertTrue(AppJob.isActive)
        assertFalse(isWorking.value)
    }

    @Test
    fun outsidePagesNothingChanges() {
        onAPage { }
        val signal = Signal(1)
        val doubled = remember(Dispatchers.Unconfined) { signal() * 2 }
        val release = doubled.addListener { }
        val changer = kotlin.concurrent.thread { signal.value = 2 }
        changer.join()
        assertEquals(ReactiveState(4), doubled.state)
        release()
    }
}
