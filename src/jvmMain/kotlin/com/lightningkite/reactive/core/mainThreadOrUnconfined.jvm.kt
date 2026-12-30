package com.lightningkite.reactive.core

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.internal.isMissing

// Read on each use rather than once: tests install and remove a main dispatcher (kotlinx-coroutines-test's setMain).
@OptIn(InternalCoroutinesApi::class)
internal actual val mainThreadOrUnconfined: CoroutineDispatcher
    get() {
        pageThread?.let { return it }
        // With kotlinx-coroutines-test on the classpath, Main throws instead of reporting itself missing until setMain.
        val main = try { Dispatchers.Main.immediate } catch (_: IllegalStateException) { return Dispatchers.Unconfined }
        return if (main.isMissing()) Dispatchers.Unconfined else main
    }
