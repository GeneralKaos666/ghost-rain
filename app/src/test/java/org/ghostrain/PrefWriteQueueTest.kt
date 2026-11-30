// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class PrefWriteQueueTest {

    @Test fun submitsApplyInCallOrder() = runBlocking {
        val applied = mutableListOf<Int>()
        val queue = PrefWriteQueue<Int>(CoroutineScope(Dispatchers.Default)) { applied += it }
        for (i in 1..500) queue.submit(i)
        queue.awaitIdle()
        assertEquals((1..500).toList(), applied)
    }

    @Test fun awaitIdleReturnsImmediatelyWhenNothingSubmitted() = runBlocking {
        val queue = PrefWriteQueue<Int>(CoroutineScope(Dispatchers.Default)) { }
        queue.awaitIdle()
    }

    @Test fun lastSubmittedValueWins() = runBlocking {
        var last = -1
        val queue = PrefWriteQueue<Int>(CoroutineScope(Dispatchers.Default)) { last = it }
        for (i in 1..1000) queue.submit(i)
        queue.awaitIdle()
        assertEquals(1000, last)
    }

    @Test fun batchEnvelopeAppliesInSubmitOrder() = runBlocking {
        val applied = mutableListOf<MatrixDataStore.WriteOp>()
        val queue = PrefWriteQueue<MatrixDataStore.WriteOp>(CoroutineScope(Dispatchers.Default)) {
            applied += it
        }
        val put = MatrixDataStore.WriteOp.Put("k", 1)
        val batch = MatrixDataStore.WriteOp.Batch(listOf("a" to 2, "b" to 3))
        val lastPut = MatrixDataStore.WriteOp.Put("k", 4)
        queue.submit(put)
        queue.submit(batch)
        queue.submit(lastPut)
        queue.awaitIdle()
        assertEquals(listOf(put, batch, lastPut), applied)
    }
}
