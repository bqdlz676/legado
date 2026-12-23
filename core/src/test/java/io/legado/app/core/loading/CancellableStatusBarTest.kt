package io.legado.app.core.loading

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FEED-LOADING-01 可取消/可收起状态条内核测试。
 * 断言：加载中可取消；取消终态重复取消安全；收起切换；失败可重试；加载不阻塞阅读；异常退化静态 loading。
 * 纯 JVM。
 */
class CancellableStatusBarTest {

    @Test
    fun `loading can be canceled into terminal state`() {
        val loading = CancellableStatus.loading("加载中")
        val canceled = CancellableStatusPolicy.cancel(loading)
        assertEquals(StatusPhase.CANCELED, canceled.phase)
        // 重复取消安全：终态不再变。
        val again = CancellableStatusPolicy.cancel(canceled)
        assertEquals(StatusPhase.CANCELED, again.phase)
    }

    @Test
    fun `non cancellable status ignores cancel`() {
        val status = CancellableStatus.loading("加载中", cancellable = false)
        assertEquals(status, CancellableStatusPolicy.cancel(status))
    }

    @Test
    fun `collapse toggles only when collapsible`() {
        val collapsible = CancellableStatus.loading("加载中", collapsible = true)
        val collapsed = CancellableStatusPolicy.toggleCollapse(collapsible)
        assertTrue(collapsed.collapsed)
        val expanded = CancellableStatusPolicy.toggleCollapse(collapsed)
        assertFalse(expanded.collapsed)

        val fixed = CancellableStatus.loading("加载中", collapsible = false)
        assertEquals(fixed, CancellableStatusPolicy.toggleCollapse(fixed))
    }

    @Test
    fun `retry available only on failed phase`() {
        val failed = CancellableStatus(
            phase = StatusPhase.FAILED, cancellable = false, collapsible = false,
            collapsed = false, message = "失败", retryLabel = "重试", blocksReading = false,
        )
        assertTrue(CancellableStatusPolicy.retryable(failed))
        assertFalse(CancellableStatusPolicy.retryable(CancellableStatus.loading("加载中")))
    }

    @Test
    fun `loading never blocks reading`() {
        assertFalse(CancellableStatusPolicy.blocksReading(CancellableStatus.loading("加载中")))
        val degraded = CancellableStatusPolicy.degraded()
        assertFalse(degraded.blocksReading)
        assertEquals(StatusPhase.LOADING, degraded.phase)
    }
}
