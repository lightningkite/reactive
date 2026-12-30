package com.lightningkite.reactive.core

import kotlinx.coroutines.CoroutineDispatcher

/**
 * On a server, state that only the page that made it may use.  Pages render at the same time for different people, so
 * state they shared would be neither safe nor private.  Clients have no such pages, and this does nothing there.
 */
@InternalReactiveApi
public expect abstract class PageBound() {
    internal fun checkPage()
}

/** The thread of the page that this code renders on a server, which is that page's main thread. */
internal expect val pageThread: CoroutineDispatcher?
