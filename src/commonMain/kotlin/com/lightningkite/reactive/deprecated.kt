package com.lightningkite.readable

import com.lightningkite.reactive.context.ReactiveContext
import com.lightningkite.reactive.core.AppScope
import com.lightningkite.reactive.core.BaseReactive
import com.lightningkite.reactive.core.BaseReactiveValue
import com.lightningkite.reactive.core.Emitter
import com.lightningkite.reactive.core.InternalReactiveApi
import com.lightningkite.reactive.core.InternalReactiveWrapper
import com.lightningkite.reactive.core.LateInitSignal
import com.lightningkite.reactive.core.MutableReactive
import com.lightningkite.reactive.core.MutableReactiveValue
import com.lightningkite.reactive.core.mainThreadOrUnconfined
import com.lightningkite.reactive.core.MutableRemember
import com.lightningkite.reactive.core.MutableValue
import com.lightningkite.reactive.core.MutableWithReactiveValue
import com.lightningkite.reactive.core.RawReactive
import com.lightningkite.reactive.core.Reactive
import com.lightningkite.reactive.core.ReactiveState
import com.lightningkite.reactive.core.ReactiveValue
import com.lightningkite.reactive.core.ReactiveWithMutableValue
import com.lightningkite.reactive.core.Remember
import com.lightningkite.reactive.core.Signal
import com.lightningkite.reactive.core.reactiveProcess
import com.lightningkite.reactive.core.reactiveState
import com.lightningkite.reactive.core.remember
import com.lightningkite.reactive.core.toReactiveState
import com.lightningkite.reactive.extensions.DebounceReactive
import kotlinx.coroutines.CoroutineScope
import kotlin.coroutines.CoroutineContext
import kotlin.jvm.JvmName


@Deprecated("Only exists to not break imports", level = DeprecationLevel.ERROR)
public fun <T> Nothing.bind(): Nothing = TODO()

// Naming deprecations

@Deprecated("Use Reactive", ReplaceWith("Reactive", "com.lightningkite.reactive.core"))
public typealias Readable<T> = Reactive<T>

@Deprecated("Use MutableReactive", ReplaceWith("MutableReactive", "com.lightningkite.reactive.core"))
public typealias Writable<T> = MutableReactive<T>

@Deprecated("Use Remember", ReplaceWith("Remember", "com.lightningkite.reactive.core"))
public typealias SharedReadable<T> = Remember<T>

@Deprecated("Use ReactiveValue", ReplaceWith("ReactiveValue", "com.lightningkite.reactive.core"))
public typealias ImmediateReadable<T> = ReactiveValue<T>

@Deprecated("Use MutableReactiveValue", ReplaceWith("MutableReactiveValue", "com.lightningkite.reactive.core"))
public typealias ImmediateWritable<T> = MutableReactiveValue<T>

@Deprecated("Use ReactiveWithMutableValue", ReplaceWith("ReactiveWithMutableValue", "com.lightningkite.reactive.core"))
public typealias ReadableWithImmediateWrite<T> = ReactiveWithMutableValue<T>

@Deprecated("Use MutableWithReactiveValue", ReplaceWith("MutableWithReactiveValue", "com.lightningkite.reactive.core"))
public typealias ImmediateReadableWithWrite<T> = MutableWithReactiveValue<T>

@Deprecated("Use Signal", ReplaceWith("Signal", "com.lightningkite.reactive.core"))
public typealias Property<T> = Signal<T>

@Deprecated("Use MutableRemember", ReplaceWith("MutableRemember", "com.lightningkite.reactive.core"))
public typealias LazyProperty<T> = MutableRemember<T>

@Deprecated("Use DebounceReactive", ReplaceWith("DebounceReactive", "com.lightningkite.reactive.extensions"))
public typealias DebounceReadable<T> = DebounceReactive<T>

@OptIn(InternalReactiveApi::class)
@Deprecated("Use InternalSignalWrapper", ReplaceWith("InternalSignalWrapper", "com.lightningkite.reactive.core"))
public typealias InternalReadableWrapper<T> = InternalReactiveWrapper<T>

@Deprecated("Use RawReactive", ReplaceWith("RawReactive", "com.lightningkite.reactive.core"))
public typealias RawReadable<T> = RawReactive<T>

@Deprecated("Use ReactiveState", ReplaceWith("ReactiveState", "com.lightningkite.reactive.core"))
public typealias ReadableState<T> = ReactiveState<T>

@Deprecated("Use SignalEmitter", ReplaceWith("SignalEmitter", "com.lightningkite.reactive.core"))
public typealias ReadableEmitter<T> = Emitter<T>

@Deprecated("Use MutableValue", ReplaceWith("MutableValue", "com.lightningkite.reactive.core"))
public typealias ImmediateWriteOnly<T> = MutableValue<T>

@Deprecated("Use BaseReactiveValue", ReplaceWith("BaseReactiveValue", "com.lightningkite.reactive.core"))
public typealias BaseImmediateReadable<T> = BaseReactiveValue<T>

@Deprecated("Use BaseReactive", ReplaceWith("BaseReactive", "com.lightningkite.reactive.core"))
public typealias BaseReadable<T> = BaseReactive<T>

@Deprecated("Use BaseReactive", ReplaceWith("BaseReactive", "com.lightningkite.reactive.core"))
public typealias BaseWritable<T> = BaseReactive<T>

@Deprecated("Use BaseReactiveValue", ReplaceWith("BaseReactiveValue", "com.lightningkite.reactive.core"))
public typealias BaseReadWrite<T> = BaseReactiveValue<T>

@Deprecated("Use LateInitReactiveValue", ReplaceWith("LateInitReactiveValue", "com.lightningkite.reactive.core"))
public typealias LateInitProperty<T> = LateInitSignal<T>

@Deprecated("Use remember", ReplaceWith("remember", "com.lightningkite.reactive.core"))
public fun <T> shared(coroutineContext: CoroutineContext = mainThreadOrUnconfined, useLastWhileLoading: Boolean = false, action: ReactiveContext.() -> T): Reactive<T> =
    remember(coroutineContext, useLastWhileLoading, null, action = action)

@Deprecated("Use reactiveProcess", ReplaceWith("reactiveProcess", "com.lightningkite.reactive.core"))
public fun <T> sharedProcess(scope: CoroutineScope = AppScope, emitter: suspend Emitter<T>.() -> Unit): Reactive<T> = reactiveProcess(scope, emitter)

@Deprecated("Use reactiveProcess", ReplaceWith("reactiveProcess", "com.lightningkite.reactive.core"))
@JvmName("sharedProcessReceiving")
public fun <T> CoroutineScope.sharedProcess(emitter: suspend Emitter<T>.() -> Unit): Reactive<T> = reactiveProcess(emitter)

@Deprecated("Use reactiveState", ReplaceWith("reactiveState", "com.lightningkite.reactive.core"))
public inline fun <T> readableState(action: () -> T): ReactiveState<T> = reactiveState(action)

@Deprecated("Use toReactiveState", ReplaceWith("toReactiveState", "com.lightningkite.reactive.core"))
public fun <T> Result<T>.toReadableState(): ReactiveState<T> = toReactiveState()