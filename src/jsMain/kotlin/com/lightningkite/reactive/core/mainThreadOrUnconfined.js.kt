package com.lightningkite.reactive.core

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

internal actual val mainThreadOrUnconfined: CoroutineDispatcher get() = Dispatchers.Main.immediate
