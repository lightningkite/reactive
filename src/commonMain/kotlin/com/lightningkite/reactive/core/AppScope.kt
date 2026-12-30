package com.lightningkite.reactive.core

import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlin.coroutines.CoroutineContext

public val AppJob: CompletableJob = SupervisorJob()

private val appContext = AppJob + CoroutineExceptionHandler { coroutineContext, throwable ->
    Reactive.reportException(throwable)
}
private val onMainThread by lazy { appContext + Dispatchers.Main.immediate } // Servers may have no main thread

/** For work that no part of the app should cancel.  On a server, that of each page is on its thread and ends with it. */
public val AppScope: CoroutineScope = object : CoroutineScope {
    override val coroutineContext: CoroutineContext get() = pageThread?.let { appContext + it } ?: onMainThread
}
