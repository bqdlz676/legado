package io.legado.app.ui.book.read.port

import io.legado.app.ui.book.read.host.Mode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-108 [PagingModePort] 默认实现纯 JVM 单测：三态兜底、同模式内偏移 ⇄ 页号换算、
 * 跨模式禁页号互算、非法输入安全基线。断言全部给具体期望值；不依赖 View / Android 运行时。
 */
class PagingModePortTest {

    @Test
    fun `初始为未就绪态 双侧容量为0 无失败原因`() {
        val port = DefaultPagingModePort()

        assertTrue(port.isNotReady())
        assertFalse(port.isReady())
        assertFalse(port.isFailed())
        assertEquals(null, port.error)
    }

    @Test
    fun `未就绪态换算回退安全基线 页号与偏移均为0`() {
        val port = DefaultPagingModePort()

        assertEquals(0, port.pageIndexOf(300, Mode.Vertical))
        assertEquals(0, port.offsetOfPage(3, Mode.Vertical))
    }

    @Test
    fun `attach 后落地就绪态 两种模式容量保留`() {
        val port = DefaultPagingModePort()

        port.attach(capacityVertical = 100, capacityHorizontal = 80)

        assertTrue(port.isReady())
        assertEquals(PagingPhase.READY, port.phase)
        assertEquals(null, port.error)
    }

    @Test
    fun `就绪态纵向字符偏移换算页号 按每页容量整除`() {
        val port = DefaultPagingModePort()
        port.attach(100, 80)

        assertEquals(2, port.pageIndexOf(250, Mode.Vertical))
    }

    @Test
    fun `就绪态页号换算字符偏移 按每页容量乘算`() {
        val port = DefaultPagingModePort()
        port.attach(100, 80)

        assertEquals(300, port.offsetOfPage(3, Mode.Vertical))
    }

    @Test
    fun `横向模式独立容量 偏移与页号互不串用纵向`() {
        val port = DefaultPagingModePort()
        port.attach(100, 80)

        assertEquals(2, port.pageIndexOf(160, Mode.Horizontal))
        assertEquals(160, port.offsetOfPage(2, Mode.Horizontal))
    }

    @Test
    fun `偏移为0 归页号0`() {
        val port = DefaultPagingModePort()
        port.attach(100, 80)

        assertEquals(0, port.pageIndexOf(0, Mode.Vertical))
    }

    @Test
    fun `负偏移归页号0 不崩溃不入负`() {
        val port = DefaultPagingModePort()
        port.attach(100, 80)

        assertEquals(0, port.pageIndexOf(-250, Mode.Vertical))
        assertEquals(0, port.offsetOfPage(-3, Mode.Horizontal))
    }

    @Test
    fun `detach 回到未就绪态 容量清零 换算回退基线`() {
        val port = DefaultPagingModePort()
        port.attach(100, 80)

        port.detach()

        assertTrue(port.isNotReady())
        assertEquals(0, port.pageIndexOf(250, Mode.Vertical))
        assertEquals(0, port.offsetOfPage(3, Mode.Horizontal))
    }

    @Test
    fun `markFailure 进入失败态 携带明确原因`() {
        val port = DefaultPagingModePort()

        port.markFailure("章节边界缺失")

        assertTrue(port.isFailed())
        assertEquals("章节边界缺失", port.error)
    }

    @Test
    fun `失败态换算回退安全基线 不抛穿透`() {
        val port = DefaultPagingModePort()
        port.attach(100, 80)
        port.markFailure("版式丢失")

        assertEquals(0, port.pageIndexOf(250, Mode.Vertical))
        assertEquals(0, port.offsetOfPage(3, Mode.Horizontal))
    }

    @Test
    fun `空白失败原因兜底为固定文案`() {
        val port = DefaultPagingModePort()

        port.markFailure("")

        assertEquals("位置换算失败", port.error)
    }

    @Test
    fun `失败后重新 attach 恢复就绪态`() {
        val port = DefaultPagingModePort()
        port.attach(100, 80)
        port.markFailure("版式丢失")

        port.attach(120, 90)

        assertFalse(port.isFailed())
        assertTrue(port.isReady())
        assertEquals(null, port.error)
    }

    @Test
    fun `容量为0 的模式换算返回0 不崩溃`() {
        val port = DefaultPagingModePort()
        port.attach(0, 0)

        assertEquals(0, port.pageIndexOf(100, Mode.Vertical))
        assertEquals(0, port.offsetOfPage(2, Mode.Horizontal))
    }

    @Test
    fun `负数容量按0兜底 不入负 落地就绪态`() {
        val port = DefaultPagingModePort()

        port.attach(capacityVertical = -5, capacityHorizontal = -9)

        assertTrue(port.isReady())
        assertEquals(0, port.pageIndexOf(100, Mode.Vertical))
        assertEquals(0, port.offsetOfPage(2, Mode.Horizontal))
    }
}
