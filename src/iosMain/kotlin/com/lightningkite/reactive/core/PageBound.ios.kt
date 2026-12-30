package com.lightningkite.reactive.core

import kotlinx.coroutines.CoroutineDispatcher

@InternalReactiveApi
public actual abstract class PageBound {
    internal actual inline fun checkPage() {}
}

internal actual val pageThread: CoroutineDispatcher? get() = null
