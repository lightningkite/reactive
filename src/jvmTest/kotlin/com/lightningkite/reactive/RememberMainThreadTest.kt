package com.lightningkite.reactive

import com.lightningkite.reactive.core.Reactive
import com.lightningkite.reactive.core.remember
import com.lightningkite.reactive.core.rememberSuspending
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Where there is a main thread, a calculation that suspends carries on, and notifies, on it. */
@OptIn(ExperimentalCoroutinesApi::class)
class RememberMainThreadTest {
    private lateinit var main: Thread
    private val executor = Executors.newSingleThreadExecutor { Thread(it, "main").also { main = it } }

    @BeforeTest fun installMain() = Dispatchers.setMain(executor.asCoroutineDispatcher())
    @AfterTest fun removeMain() {
        Dispatchers.resetMain()
        executor.shutdown()
    }

    private fun assertCalculatesAndNotifiesOnMain(create: () -> Reactive<Thread>) {
        val calculatedOn = CompletableDeferred<Thread>()
        val notifiedOn = CompletableDeferred<Thread>()
        runBlocking(Dispatchers.Main) {
            val observed = create()
            val release = observed.addListener {
                observed.state.onSuccess {
                    calculatedOn.complete(it)
                    notifiedOn.complete(Thread.currentThread())
                }
            }
            calculatedOn.invokeOnCompletion { release() }
        }
        runBlocking {
            assertEquals(main, calculatedOn.await())
            assertEquals(main, notifiedOn.await())
        }
    }

    @Test fun rememberSuspendingAfterDelay() = assertCalculatesAndNotifiesOnMain {
        rememberSuspending { delay(20); Thread.currentThread() }
    }

    @Test fun rememberSuspendingAfterWithContextDefault() = assertCalculatesAndNotifiesOnMain {
        rememberSuspending { withContext(Dispatchers.Default) { Thread.sleep(20) }; Thread.currentThread() }
    }

    @Test fun rememberAfterAsyncDelay() = assertCalculatesAndNotifiesOnMain {
        remember { async("wait") { delay(20) }; Thread.currentThread() }
    }
}
