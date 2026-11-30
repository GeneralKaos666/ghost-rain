// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Ordered, non-blocking write queue: exactly one consumer coroutine applies
 * operations, so application order matches submit order even when writes are
 * submitted from the same thread in a burst (a slider drag).
 *
 * `Dispatchers.IO` hands each `launch` to a free thread, which is why a plain
 * `launch` per write can persist an earlier value last. This class keeps the
 * ordering guarantee in one place, and gives tests a deterministic
 * [awaitIdle].
 */
internal class PrefWriteQueue<T>(
        private val scope: CoroutineScope,
        private val applyOp: suspend (T) -> Unit
) {

    private data class Envelope<T>(val op: T, val done: CompletableDeferred<Unit>)

    private val channel = Channel<Envelope<T>>(Channel.UNLIMITED)
    private val lock = Any()
    private var lastSubmitted: CompletableDeferred<Unit>? = null

    init {
        scope.launch {
            for (envelope in channel) {
                try {
                    applyOp(envelope.op)
                } catch (_: Exception) {
                    // applyOp owns failure reporting; the queue keeps draining.
                } finally {
                    envelope.done.complete(Unit)
                }
            }
        }
    }

    /** Enqueue [op]; returns without waiting for it to be applied. */
    fun submit(op: T) {
        val done = CompletableDeferred<Unit>()
        synchronized(lock) { lastSubmitted = done }
        channel.trySend(Envelope(op, done))
    }

    /** Suspend until the most recently submitted op has been applied. */
    suspend fun awaitIdle() {
        val done = synchronized(lock) { lastSubmitted } ?: return
        done.await()
    }
}
