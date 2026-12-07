package com.example.core

import android.os.Process
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One place that decides WHEN heavy work may run, so it never competes with the thread that draws the list.
 *
 *  - Every scrolling list reports itself through [setScrolling] (see ui/common/TrackScroll.kt).
 *  - [heavy] runs maintenance jobs (library sync, thumbnail warm-up, update check) strictly ONE AT A TIME,
 *    on a single low-priority thread, and only while nothing is scrolling.
 *  - [awaitCalm] lets other code (the thumbnail loader) wait for the same quiet moment.
 */
object Background {

    private val scrollers = HashSet<Any>()
    private val _scrolling = MutableStateFlow(false)

    /** True while at least one list is being dragged or flung. */
    val scrolling: StateFlow<Boolean> = _scrolling.asStateFlow()

    fun setScrolling(owner: Any, active: Boolean) {
        synchronized(scrollers) {
            if (active) scrollers.add(owner) else scrollers.remove(owner)
            _scrolling.value = scrollers.isNotEmpty()
        }
    }

    /** One thread, background priority: maintenance work can never take CPU time from the UI thread. */
    private val lane: CoroutineDispatcher = Executors.newSingleThreadExecutor { task ->
        Thread({ Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND); task.run() }, "sk-heavy").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    private val oneAtATime = Semaphore(1)

    /**
     * Suspends until no list has scrolled for [quietMs].
     * [maxWaitMs] = 0 waits as long as it takes. A positive value gives up waiting after that long (used by thumbnails,
     * so a slow drag still fills in pictures while a fast fling, which is cancelled anyway, does no work at all).
     */
    suspend fun awaitCalm(quietMs: Long = 300L, maxWaitMs: Long = 0L) {
        suspend fun wait() {
            while (true) {
                _scrolling.first { !it }
                delay(quietMs)
                if (!_scrolling.value) return
            }
        }
        if (maxWaitMs > 0) withTimeoutOrNull(maxWaitMs) { wait() } else wait()
    }

    /**
     * Runs [block] on the heavy lane after [startDelayMs], when the list is calm, and never together with another
     * heavy job. Because jobs queue on a one-permit semaphore, "one by one" is guaranteed.
     */
    suspend fun <T> heavy(startDelayMs: Long = 0L, block: suspend () -> T): T {
        if (startDelayMs > 0) delay(startDelayMs)
        return oneAtATime.withPermit {
            awaitCalm()
            withContext(lane) { block() }
        }
    }
}
