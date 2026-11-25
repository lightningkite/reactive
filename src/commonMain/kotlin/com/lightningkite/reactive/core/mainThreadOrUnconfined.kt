package com.lightningkite.reactive.core

import kotlinx.coroutines.CoroutineDispatcher

/**
 * Where [remember] and its relatives calculate by default.
 *
 * Reactive state and its listeners (UI bindings among them) are not thread-safe, so where there is a main thread they
 * live on it: `Dispatchers.Main.immediate` runs in place when already there, and brings a calculation that suspended
 * back to it whichever thread resumed it.  Without one (a JVM server rendering pages, a plain JVM test) there is no
 * thread to keep to, and calculations run wherever they are started or resumed.
 */
internal expect val mainThreadOrUnconfined: CoroutineDispatcher
