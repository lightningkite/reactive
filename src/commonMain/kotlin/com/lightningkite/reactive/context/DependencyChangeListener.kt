package com.lightningkite.reactive.context

import com.lightningkite.reactive.core.Listenable
import com.lightningkite.reactive.core.Reactive
import com.lightningkite.reactive.core.ReactiveState
import com.lightningkite.reactive.core.ReactiveValue
import com.lightningkite.reactive.core.addAndRunListener
import kotlinx.coroutines.*
import kotlin.coroutines.*

public abstract class DependencyChangeListener : DependencyTracker(), CoroutineContext.Element {
    override val key: CoroutineContext.Key<DependencyChangeListener> get() = Key

    public object Key : CoroutineContext.Key<DependencyChangeListener>

    public abstract fun onDependencyChange()
    public open fun onDependencyNotReady(): Unit = onDependencyChange()

    /** What went back to loading since the run started, whether or not this run read it. */
    internal val loadingAgain: ArrayList<Any> = ArrayList()
}

private fun <T> Continuation<T>.resumeState(state: ReactiveState<T>) {
    state.handle(
        success = { resume(it) },
        exception = { resumeWithException(it) },
        notReady = { resumeWithException(CancellationException("State not ready")) }
    )
}

public suspend fun rerunOn(listenable: Listenable) {
    currentCoroutineContext()[DependencyChangeListener.Key]?.let {
        if (it.existingDependency(listenable) == null) {
            it.registerDependency(listenable, listenable.addListener { it.onDependencyChange() })
        }
    }
}

public suspend inline operator fun <T> Reactive<T>.invoke(): T = await()
public suspend inline operator fun <T> ReactiveValue<T>.invoke(): T = await()
public suspend inline fun <T> Reactive<T>.exception(): Exception? = state { it.exception }

public suspend fun <T, V> Reactive<T>.state(get: (ReactiveState<T>) -> V): V {
    return currentCoroutineContext()[DependencyChangeListener.Key]?.let {
        // and the value is ready to go, just add the listener and proceed with the value.
        var last = state.let(get)
        // This listener only notices what [get] returns, so other reads of the same source need their own.
        val key = this to get
        if(it.existingDependency(key) == null) {
            it.registerDependency(key, addListener {
                val newVal = state.let(get)
                if (last != newVal) {
                    last = newVal
                    it.onDependencyChange()
                }
            })
            // Repull in case of activation
            last = state.let(get)
        }
        last
    } ?: state.let(get)
}

public suspend fun <T> Reactive<T>.state(): ReactiveState<T> {
    return currentCoroutineContext()[DependencyChangeListener.Key]?.let {
        // and the value is ready to go, just add the listener and proceed with the value.
        var last = state
        if(it.existingDependency(this) == null) {
            it.registerDependency(this, addListener {
                val newVal = state
                if (last != newVal) {
                    last = newVal
                    it.onDependencyChange()
                }
            })
            // Repull in case of activation
            last = state
        }
        last
    } ?: state
}

public suspend fun <T> ReactiveValue<T>.await(): T {
    return currentCoroutineContext()[DependencyChangeListener.Key]?.let {
        // and the value is ready to go, just add the listener and proceed with the value.
        var last = value
        if(it.existingDependency(this) == null) {
            it.registerDependency(this, addListener {
                val newVal = value
                if (last != newVal) {
                    last = newVal
                    it.onDependencyChange()
                }
            })
            // Repull in case of activation
            last = value
        }
        last
    } ?: value
}

public suspend fun <T> Reactive<T>.await(): T {
    return currentCoroutineContext()[DependencyChangeListener.Key]?.let {
        var cont: Continuation<T>? = null
        // Taken before resuming, as what resumes may change this very value.
        fun takeWaiting() = cont.also { cont = null }
        val listening = it.existingDependency(this) != null
        if (!listening) {
            it.registerDependency(this, addListener {
                state.handle(
                    success = { r -> takeWaiting()?.resume(r) ?: it.onDependencyChange() },
                    exception = { r -> takeWaiting()?.resumeWithException(r) ?: it.onDependencyChange() },
                    notReady = {
                        if(cont == null) {
                            it.loadingAgain += this
                            it.onDependencyNotReady()
                        }
                    }
                )
            })
        }

        this.state.handle(
            success = { return@let it },
            exception = { throw it },
            notReady = {
                // The listener belongs to an earlier read, maybe of a cancelled run, and resumes only that one.
                if (listening) return@let awaitOnce()
                return@let suspendCancellableCoroutine {
                    cont = it
                    it.invokeOnCancellation { cont = null }
                }
            }
        )
    } ?: awaitOnce()
}

/**
 * Reads the current value, waiting for one if there isn't one yet.
 *
 * A ready state is taken as-is, with no subscription: readiness means some other listener - or the
 * source's own nature, as with a `Signal` - is keeping that value current. Only [ReactiveState.notActive]
 * and notReady require listening, and the subscription is released as soon as a value arrives.
 */
public suspend fun <T> Reactive<T>.awaitOnce(): T {
    val state = state
    @Suppress("DEPRECATION")
    return if (state.ready) state.get()
    else suspendCancellableCoroutine {
        // Not ready, or nothing is maintaining a value: either way we have to listen, which is
        // also what activates a lazy source so it calculates one.
        var remover: (() -> Unit)? = null
        var alreadyRun = false
        var done = false
        remover = addAndRunListener {
            val state = this.state
            if (state.ready && !done) {
                done = true
                it.resumeState(state)
                remover?.invoke() ?: run {
                    alreadyRun = true
                }
            }
        }
        if (alreadyRun) remover.invoke()
        it.invokeOnCancellation { remover.invoke() }
    }
}