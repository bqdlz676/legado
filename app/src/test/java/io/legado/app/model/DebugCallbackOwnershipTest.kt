package io.legado.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * 调试回调的持有权互斥契约守卫。
 *
 * 守的边界：既有回调不能被覆盖，只有持有者能释放 / 取消；活动持有者不可替换；源校验与调试回调互斥；
 * 并发抢锁只产生单一赢家，回调归属与赢家一致。
 */
class DebugCallbackOwnershipTest {

    @Test
    fun existingCallbackCannotBeOverwritten() {
        val ui = callback()
        val mcp = callback()
        assertTrue(Debug.tryAcquireCallback(ui))
        try {
            assertFalse(Debug.tryAcquireCallback(mcp))
            assertSame(ui, Debug.callback)
        } finally {
            Debug.cancelDebug(ui)
        }
    }

    @Test
    fun onlyOwnerCanReleaseOrCancel() {
        val owner = callback()
        val other = callback()
        assertTrue(Debug.tryAcquireCallback(owner))
        try {
            assertFalse(Debug.cancelDebug(other))
            assertSame(owner, Debug.callback)
            assertTrue(Debug.cancelDebug(owner))
            assertTrue(Debug.callback == null)
        } finally {
            Debug.cancelDebug(owner)
        }
    }

    @Test
    fun activeOwnerCannotBeReplaced() {
        val owner = callback()
        val replacement = callback()
        assertTrue(Debug.tryAcquireCallback(owner))
        try {
            assertFalse(Debug.tryAcquireCallback(replacement))
            assertSame(owner, Debug.callback)
        } finally {
            Debug.cancelDebug(owner)
        }
    }

    @Test
    fun sourceCheckingAndDebugCallbackAreMutuallyExclusive() {
        val owner = callback()
        assertTrue(Debug.tryStartChecking())
        try {
            assertFalse(Debug.tryStartChecking())
            assertFalse(Debug.tryAcquireCallback(owner))
        } finally {
            Debug.finishChecking()
        }
        assertTrue(Debug.tryAcquireCallback(owner))
        try {
            assertFalse(Debug.tryStartChecking())
        } finally {
            Debug.cancelDebug(owner)
        }
    }

    @Test(timeout = 5_000)
    fun concurrentAcquireHasSingleOwner() {
        val first = callback()
        val second = callback()
        val start = CountDownLatch(1)
        val done = CountDownLatch(2)
        val acquired = AtomicInteger()
        val winner = AtomicReference<Debug.Callback>()

        listOf(first, second).forEach { candidate ->
            Thread {
                // 5s 兜底：start 是纯内存放行 latch；超时未放行则不参与竞争，
                // done 仍正常计数，主线程 done.await(2s) 会以可读断言失败报出，避免 worker 永久阻塞。
                if (start.await(5, TimeUnit.SECONDS)) {
                    if (Debug.tryAcquireCallback(candidate)) {
                        acquired.incrementAndGet()
                        winner.set(candidate)
                    }
                }
                done.countDown()
            }.start()
        }

        try {
            start.countDown()
            assertTrue(done.await(2, TimeUnit.SECONDS))
            assertEquals(1, acquired.get())
            assertSame(winner.get(), Debug.callback)
        } finally {
            winner.get()?.let { Debug.cancelDebug(it) }
        }
    }

    private fun callback() = object : Debug.Callback {
        override fun printLog(state: Int, msg: String) = Unit
    }
}
