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
}
