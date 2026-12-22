package com.lightningkite.reactive.core

import com.lightningkite.reactive.context.ReactiveContext
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration


/**
 * Creates a mutable reactive value that can be set directly or calculated automatically.
 *
 * This is essentially the same as [remember], but allows the value to be manually set. The initial
 * value is calculated in a [ReactiveContext], updating when dependencies change. However, once a value
 * is manually set it will stop the calculation and instead behave like a [Signal].
 *
 * Note:
 * - `mutableRemember` is lazy: if it has no listeners, it will not calculate a value. Reading its state while it has none, and has not been set, reports [ReactiveState.Companion.notActive].
 * - Listeners are only notified if the calculated or set value changes.
 *
 * Example:
 * ```kotlin
 * val a = Signal(0)
 * val b = Signal(1)
 * val sum: ReactiveWithMutableValue<Int> = mutableRemember { a() + b() } // calculates '1' and shares result
 * sum.value = 42 // overrides automatic calculation and shares new value '42'
 * ```
 *
 * @param useLastWhileLoading If true, uses the last known value while recalculating.
 * @param coroutineContext The coroutine context for running the calculation (default: `Dispatchers.Main.immediate`, or `Dispatchers.Unconfined` where there is no main dispatcher).
 * @param initialValue The block to compute the initial value reactively.
 * @return A mutable reactive value that can be set or calculated automatically.
 *
 * @see remember
 */
public fun <T> mutableRemember(
    useLastWhileLoading: Boolean = false,
    coroutineContext: CoroutineContext = mainThreadOrUnconfined,
    initialValue: ReactiveContext.() -> T
): ReactiveWithMutableValue<T> = MutableRemember(true, useLastWhileLoading, coroutineContext, null, initialValue)

/**
 * A mutable reactive value that can be set directly or calculated automatically from dependencies. It is a
 * mutable version of [Remember].
 *
 * When not overridden, the value is calculated in a reactive context and updates automatically when dependencies change.
 * When overridden by direct assignment, automatic calculation is paused until `reset()` is called.
 *
 * Note:
 * - `MutableRemember` is lazy: if it has no listeners, it will not calculate a value. Reading its state while it has none, and has not been set, reports [ReactiveState.Companion.notActive].
 * - Listeners are only notified if the calculated or set value changes.
 * - The `reset()` method restores automatic calculation and updates the value from dependencies.
 *
 * @property stopListeningWhenOverridden If true, stops listening to dependencies when overridden.
 * @property useLastWhileLoading If true, uses the last known value while recalculating.
 * @param coroutineContext The coroutine context for running the calculation.
 * @param initialValue The block to compute the initial value reactively.
 *
 * @see Remember
 */
public class MutableRemember<T>(
    private val stopListeningWhenOverridden: Boolean = true,
    private val useLastWhileLoading: Boolean = false,
    coroutineContext: CoroutineContext = mainThreadOrUnconfined,
    deactivationDelay: Duration? = null,
    initialValue: ReactiveContext.() -> T
): ReactiveWithMutableValue<T>, BaseReactive<T>() {
    public var overridden: Boolean = false
        private set

    private val remember = Remember(coroutineContext, useLastWhileLoading, deactivationDelay, action = initialValue)
    private var forget: (()->Unit)? = null

    private fun startListening() {
        forget = remember.addListener {
            if (!overridden) state = remember.state
        }
        val currentRememberedState = remember.state
        if (!overridden && (!useLastWhileLoading || currentRememberedState.ready)) state = currentRememberedState
    }
    private fun stopListening() {
        forget?.invoke()
        forget = null
    }

    override var state: ReactiveState<T>
        get() {
            if (!overridden && forget == null) return ReactiveState.notActive
            return super.state
        }
        set(value) {
            super.state = value
        }

    override fun activate() {
        if (!overridden && forget == null) startListening()
    }
    override fun deactivate() {
        if (forget == null) return
        stopListening()
        if (!overridden && !useLastWhileLoading) state = ReactiveState.notReady
    }

    override fun valueSet(value: T) {
        if (!overridden) {
            overridden = true
            if (stopListeningWhenOverridden) stopListening()
        }
        state = ReactiveState(value)
    }

    /**
     * Restores automatic calculation and updates the value from dependencies.
     * If the value was overridden, this resumes listening and updates the value, once there are listeners.
     *
     * Note:
     * - If this [MutableRemember] has not been manually set this method does nothing.
     * - This does not forcefully notify listeners. If the value calculated after resetting is the same as the previously set value,
     *   then no listeners will be notified.
     */
    public fun reset() {
        if (overridden) {
            overridden = false
            if (listenerCount > 0 && forget == null) {
                startListening()
                return
            }

            val currentSharedState = remember.state
            if (!useLastWhileLoading || currentSharedState.ready) {
                state = currentSharedState
                // useLastWhileLoading = true: If shared is not ready, the state will remain as the previously set value until shared is ready.
            }
        }
    }
}
