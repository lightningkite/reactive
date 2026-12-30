package com.lightningkite.reactive.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext

@InternalReactiveApi
public actual abstract class PageBound {
    private val page = RenderThread.current

    internal actual fun checkPage() {
        if (RenderThread.inUse) RenderThread.check(this, page)
    }
}

internal actual val pageThread: CoroutineDispatcher? get() = RenderThread.current

/** The main thread of one page, on a server that renders many pages at once. */
@InternalReactiveApi
public open class RenderThread : CoroutineDispatcher(), AutoCloseable {
    private class Worker(val owner: RenderThread, task: Runnable) : Thread(task, "Render") {
        init { isDaemon = true }
    }

    // A page that waits for data gives its thread back after a while, and gets a new one when the data arrives.
    private val executor = ThreadPoolExecutor(1, 1, 100, TimeUnit.MILLISECONDS, LinkedBlockingQueue()) { Worker(this, it) }
        .apply { allowCoreThreadTimeOut(true) }

    private val coroutines = executor.asCoroutineDispatcher()

    /**
     * Fails with the first use of state that isn't this page's.  Whatever used it may have handled the exception, or
     * have been a coroutine that the page now waits for in vain.
     */
    public val misuse: CompletableDeferred<Unit> = CompletableDeferred()

    init { inUse = true }

    override fun isDispatchNeeded(context: CoroutineContext): Boolean = current !== this
    override fun dispatch(context: CoroutineContext, block: Runnable): Unit = coroutines.dispatch(context, block)

    /** Ends the thread.  What still runs in coroutines is cancelled once it suspends. */
    override fun close(): Unit = executor.shutdown()

    public companion object {
        @Volatile
        internal var inUse: Boolean = false

        public val current: RenderThread? get() = if (inUse) (Thread.currentThread() as? Worker)?.owner else null

        internal fun check(state: PageBound, page: RenderThread?) {
            val here = current
            if (page === here) return
            if (here == null && page!!.executor.isShutdown) return // Coroutines it cancelled are cleaning up
            val name = state::class.java.name
            val failure = IllegalStateException(
                if (here == null) "This thread used a $name of a page that a server renders. Use it in the page's own coroutines, not on another dispatcher."
                else "A page used a $name that ${if (page == null) "was made outside any page" else "another page made"}. " +
                    "A server renders pages for different people at once, so each needs its own reactive state. " +
                    "Instead of at top level or in an object, keep it in the page, or in its ElementContext to use it throughout the app."
            )
            (here ?: page)?.misuse?.completeExceptionally(failure)
            throw failure
        }
    }
}
