package io.legado.app.core.paginate.flow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FlowPlanner] 分页流单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：正常态整段优先同页、顺序装箱；无块、可用高过小、孤行无法消除三类
 * 边界显式分流；超长段按行跨页切分、孤行可下移时移到下一页首块；单块极端值与重复调用
 * 确定性逐条断言。每条用例标注「改坏哪条规则会让它红」。
 */
class FlowPlannerTest {

    /** 夹具快捷构造块条目。 */
    private fun span(index: Int, lines: Int, height: Double) = BlockSpan(index, lines, height)

    /** 夹具快捷发起分页流。 */
    private fun flow(spans: List<BlockSpan>, availHeight: Double, atMs: Long = 8_000) =
        FlowPlanner.flow(spans, availHeight, atMs)

    @Test
    fun `正常态整段优先同页顺序装箱`() {
        // 红点：整段被拆行跨页，或装箱顺序颠倒。
        // 两块各 48，可用高 60：各自独占一页，页尾均为多行块，无孤行触发。
        val result = flow(listOf(span(0, 2, 48.0), span(1, 2, 48.0)), availHeight = 60.0)
        assertTrue(result is FlowResult.Flowed)
        val flowed = result as FlowResult.Flowed
        assertEquals(2, flowed.totalPages)
        assertEquals(2, flowed.totalBlocks)
        assertEquals(4, flowed.totalLines)
        assertEquals(listOf(PageSpan(0, 0, 2, 48.0), PageSpan(1, 1, 2, 48.0)), flowed.pages)
        assertEquals(8_000, flowed.atMs)
    }

    @Test
    fun `孤行可下移时移到下一页首块`() {
        // 红点：尾块单行未下移，页尾留下孤行；或下移后占高超下一页可用高。
        // b0 48 + b1 24 居第一页；下一页 b2 48，加 b1 共 72 ≤ 96，b1 下移作第二页首块。
        val result = flow(
            listOf(span(0, 2, 48.0), span(1, 1, 24.0), span(2, 2, 48.0)),
            availHeight = 96.0,
        )
        val flowed = result as FlowResult.Flowed
        assertEquals(2, flowed.totalPages)
        assertEquals(PageSpan(0, 0, 2, 48.0), flowed.pages[0])
        assertEquals(PageSpan(1, 2, 3, 72.0), flowed.pages[1])
    }

    @Test
    fun `无块分流 NoBlocks`() {
        // 红点：空清单造出零页占位，上层拿到空白页计划。
        val result = flow(emptyList(), availHeight = 60.0)
        assertTrue(result is FlowResult.NoBlocks)
        assertTrue((result as FlowResult.NoBlocks).reason.isNotBlank())
    }

    @Test
    fun `可用高为零分流 HeightTooSmall`() {
        // 红点：零高度未拦截，装箱占高比较口径崩坏。
        val result = flow(listOf(span(0, 2, 48.0)), availHeight = 0.0)
        assertTrue(result is FlowResult.HeightTooSmall)
        assertTrue((result as FlowResult.HeightTooSmall).reason.isNotBlank())
    }

    @Test
    fun `可用高小于最小行高分流 HeightTooSmall`() {
        // 红点：放不下一行仍装箱，页内出现占高越界的残页。
        val result = flow(listOf(span(0, 1, 40.0)), availHeight = 20.0)
        assertTrue(result is FlowResult.HeightTooSmall)
        assertTrue((result as FlowResult.HeightTooSmall).reason.isNotBlank())
    }

    @Test
    fun `行数非正的坏测量分流 HeightTooSmall`() {
        // 红点：行数为 0 的坏块未拦截，除零或空页混入计划。
        val result = flow(listOf(span(0, 0, 24.0)), availHeight = 60.0)
        assertTrue(result is FlowResult.HeightTooSmall)
        assertTrue((result as FlowResult.HeightTooSmall).reason.isNotBlank())
    }

    @Test
    fun `孤行无法消除时降级并保留页清单`() {
        // 红点：移不动的孤行被静默丢页，或降级态不带已切出页清单。
        // b0 40 + b1 20 居第一页；下一页 b2 60，加 b1 共 80 > 60，b1 移不动，孤行保留。
        val result = flow(
            listOf(span(0, 2, 40.0), span(1, 1, 20.0), span(2, 3, 60.0)),
            availHeight = 60.0,
        )
        assertTrue(result is FlowResult.OrphanDegraded)
        val degraded = result as FlowResult.OrphanDegraded
        assertTrue(degraded.reason.contains("#1"))
        assertEquals(2, degraded.totalPages)
        assertEquals(3, degraded.totalBlocks)
        assertEquals(6, degraded.totalLines)
        assertEquals(PageSpan(0, 1, 3, 60.0), degraded.pages[0])
        assertEquals(PageSpan(2, 2, 3, 60.0), degraded.pages[1])
    }

    @Test
    fun `超长段按行跨页切分`() {
        // 红点：超长段被整页裁掉，或不按行余数跨到下一页。
        // 6 行 120，可用高 60、行高 20：第一页装 3 行 60，余数 3 行 60 落第二页。
        val result = flow(listOf(span(0, 6, 120.0)), availHeight = 60.0)
        val flowed = result as FlowResult.Flowed
        assertEquals(2, flowed.totalPages)
        assertEquals(PageSpan(0, 0, 3, 60.0), flowed.pages[0])
        assertEquals(PageSpan(0, 0, 3, 60.0), flowed.pages[1])
    }

    @Test
    fun `极端单块独占一页`() {
        // 红点：单块被补空页，或占高算成多页。
        val result = flow(listOf(span(0, 1, 24.0)), availHeight = 48.0)
        val flowed = result as FlowResult.Flowed
        assertEquals(1, flowed.totalPages)
        assertEquals(PageSpan(0, 0, 1, 24.0), flowed.pages.single())
    }

    @Test
    fun `同输入两次分页结果逐字一致`() {
        // 红点：装箱遍历含不确定顺序，两次输出不等。
        val blocks = listOf(span(0, 2, 48.0), span(1, 1, 24.0), span(2, 3, 60.0))
        val first = flow(blocks, availHeight = 60.0)
        val second = flow(blocks, availHeight = 60.0)
        assertEquals(first, second)
    }
}
