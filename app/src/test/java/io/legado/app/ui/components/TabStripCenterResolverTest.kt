package io.legado.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB282 页签居中偏移判定单测（纯 JVM，只用 org.junit + java 算术，不引 Compose / Android 类型）。
 *
 * 对账口径：六类边界各走 sealed 拒绝态或确定序；合法输入按「总宽 ≤ 视口不滚动 / 居中偏移 /
 * 首端夹取 / 末端夹取」四档出偏移；同一输入幂等。B 段只认云端 CI 单测结果，本件不在本机执行。
 */
class TabStripCenterResolverTest {

    // ─────────────────────────── 夹具 ───────────────────────────

    /** 夹具 A：三等宽 100，视口 200，无间距无内边距；总宽 300，最大可滚 100。 */
    private val aWidths = listOf(100, 100, 100)
    private const val A_VIEWPORT = 200

    /** 夹具 B：两宽 80，视口 200；总宽 160，一屏放得下。 */
    private val bWidths = listOf(80, 80)
    private const val B_VIEWPORT = 200

    /** 夹具 C：三宽 60，间距 10，首末内边距 20，视口 180；总宽 240，最大可滚 60。 */
    private val cWidths = listOf(60, 60, 60)
    private const val C_VIEWPORT = 180
    private const val C_LEADING = 20
    private const val C_TRAILING = 20
    private const val C_GAP = 10

    private fun resolved(state: TabStripCenterState): TabStripCenterState.Resolved =
        state as TabStripCenterState.Resolved

    private fun rejected(state: TabStripCenterState): TabStripCenterState.Rejected =
        state as TabStripCenterState.Rejected

    // ─────────────────────────── 拒绝态 ───────────────────────────

    @Test
    fun `空页签列表拒绝为 EMPTY_TABS 不出零偏移兜底`() {
        val state = TabStripCenterResolver.resolve(
            tabWidths = emptyList(),
            viewportWidth = A_VIEWPORT,
            selectedIndex = 0,
        )

        assertEquals(TabStripCenterRejectReason.EMPTY_TABS, rejected(state).reason)
        assertTrue(rejected(state).message.isNotEmpty())
    }

    @Test
    fun `选中索引为负拒绝为 INDEX_OUT_OF_RANGE`() {
        val state = TabStripCenterResolver.resolve(aWidths, A_VIEWPORT, selectedIndex = -1)

        assertEquals(TabStripCenterRejectReason.INDEX_OUT_OF_RANGE, rejected(state).reason)
    }

    @Test
    fun `选中索引等于页签数拒绝为 INDEX_OUT_OF_RANGE`() {
        val state = TabStripCenterResolver.resolve(aWidths, A_VIEWPORT, selectedIndex = 3)

        assertEquals(TabStripCenterRejectReason.INDEX_OUT_OF_RANGE, rejected(state).reason)
    }

    @Test
    fun `页签宽为负拒绝为 NEGATIVE_TAB_WIDTH 并留痕序号`() {
        val state = TabStripCenterResolver.resolve(
            tabWidths = listOf(100, -30, 100),
            viewportWidth = A_VIEWPORT,
            selectedIndex = 2,
        )

        assertEquals(TabStripCenterRejectReason.NEGATIVE_TAB_WIDTH, rejected(state).reason)
        assertTrue(rejected(state).message.contains("1"))
    }

    @Test
    fun `视口宽为零拒绝为 VIEWPORT_INVALID`() {
        val state = TabStripCenterResolver.resolve(aWidths, viewportWidth = 0, selectedIndex = 1)

        assertEquals(TabStripCenterRejectReason.VIEWPORT_INVALID, rejected(state).reason)
    }

    @Test
    fun `视口宽为负拒绝为 VIEWPORT_INVALID`() {
        val state = TabStripCenterResolver.resolve(aWidths, viewportWidth = -5, selectedIndex = 1)

        assertEquals(TabStripCenterRejectReason.VIEWPORT_INVALID, rejected(state).reason)
    }

    @Test
    fun `首内边距为负拒绝为 INSET_INVALID`() {
        val state = TabStripCenterResolver.resolve(
            tabWidths = aWidths,
            viewportWidth = A_VIEWPORT,
            selectedIndex = 1,
            leadingPadding = -1,
        )

        assertEquals(TabStripCenterRejectReason.INSET_INVALID, rejected(state).reason)
    }

    @Test
    fun `末内边距为负拒绝为 INSET_INVALID`() {
        val state = TabStripCenterResolver.resolve(
            tabWidths = aWidths,
            viewportWidth = A_VIEWPORT,
            selectedIndex = 1,
            trailingPadding = -1,
        )

        assertEquals(TabStripCenterRejectReason.INSET_INVALID, rejected(state).reason)
    }

    @Test
    fun `页签间距为负拒绝为 INSET_INVALID`() {
        val state = TabStripCenterResolver.resolve(
            tabWidths = aWidths,
            viewportWidth = A_VIEWPORT,
            selectedIndex = 1,
            tabGap = -1,
        )

        assertEquals(TabStripCenterRejectReason.INSET_INVALID, rejected(state).reason)
    }

    @Test
    fun `校验顺序 视口闸先于空条闸 空条配零视口落 VIEWPORT_INVALID`() {
        val state = TabStripCenterResolver.resolve(
            tabWidths = emptyList(),
            viewportWidth = 0,
            selectedIndex = 0,
        )

        assertEquals(TabStripCenterRejectReason.VIEWPORT_INVALID, rejected(state).reason)
    }

    // ─────────────────────────── 一屏放得下 ───────────────────────────

    @Test
    fun `总宽小于视口落 FITS_VIEWPORT 偏移恒为零`() {
        val state = TabStripCenterResolver.resolve(bWidths, B_VIEWPORT, selectedIndex = 1)
        val resolved = resolved(state)

        assertEquals(TabStripFit.FITS_VIEWPORT, resolved.fit)
        assertEquals(0, resolved.offset)
        assertEquals(0, resolved.maxOffset)
        assertEquals(160, resolved.contentWidth)
        assertEquals(80, resolved.selectedLeft)
        assertEquals(160, resolved.selectedRight)
    }

    @Test
    fun `总宽恰等于视口边界仍落 FITS_VIEWPORT 不滚动`() {
        val state = TabStripCenterResolver.resolve(
            tabWidths = listOf(100, 100),
            viewportWidth = 200,
            selectedIndex = 1,
        )
        val resolved = resolved(state)

        assertEquals(TabStripFit.FITS_VIEWPORT, resolved.fit)
        assertEquals(0, resolved.offset)
        assertEquals(0, resolved.maxOffset)
    }

    @Test
    fun `一屏放得下时选中末签也不给偏移`() {
        val state = TabStripCenterResolver.resolve(bWidths, B_VIEWPORT, selectedIndex = 1)

        assertEquals(0, resolved(state).offset)
    }

    // ─────────────────────────── 居中与夹取 ───────────────────────────

    @Test
    fun `首签居中需要负偏移 夹取 EDGE_START 偏移为零`() {
        val state = TabStripCenterResolver.resolve(aWidths, A_VIEWPORT, selectedIndex = 0)
        val resolved = resolved(state)

        assertEquals(TabStripFit.EDGE_START, resolved.fit)
        assertEquals(0, resolved.offset)
        assertEquals(0, resolved.selectedLeft)
        assertEquals(100, resolved.selectedRight)
        assertEquals(100, resolved.maxOffset)
    }

    @Test
    fun `中间签居中偏移为理想值 落 CENTERED`() {
        val state = TabStripCenterResolver.resolve(aWidths, A_VIEWPORT, selectedIndex = 1)
        val resolved = resolved(state)

        assertEquals(TabStripFit.CENTERED, resolved.fit)
        assertEquals(50, resolved.offset)
        assertEquals(100, resolved.selectedLeft)
        assertEquals(200, resolved.selectedRight)
    }

    @Test
    fun `末签居中需要越过末端 夹取 EDGE_END 偏移等于最大可滚偏移`() {
        val state = TabStripCenterResolver.resolve(aWidths, A_VIEWPORT, selectedIndex = 2)
        val resolved = resolved(state)

        assertEquals(TabStripFit.EDGE_END, resolved.fit)
        assertEquals(100, resolved.offset)
        assertEquals(resolved.maxOffset, resolved.offset)
        assertEquals(200, resolved.selectedLeft)
        assertEquals(300, resolved.selectedRight)
    }

    @Test
    fun `带内边距与间距时中间签居中偏移计入前缀几何`() {
        val state = TabStripCenterResolver.resolve(
            tabWidths = cWidths,
            viewportWidth = C_VIEWPORT,
            selectedIndex = 1,
            leadingPadding = C_LEADING,
            trailingPadding = C_TRAILING,
            tabGap = C_GAP,
        )
        val resolved = resolved(state)

        assertEquals(TabStripFit.CENTERED, resolved.fit)
        assertEquals(30, resolved.offset)
        assertEquals(240, resolved.contentWidth)
        assertEquals(60, resolved.maxOffset)
        assertEquals(90, resolved.selectedLeft)
        assertEquals(150, resolved.selectedRight)
    }

    @Test
    fun `带内边距与间距时末签夹取 EDGE_END 偏移为最大可滚偏移`() {
        val state = TabStripCenterResolver.resolve(
            tabWidths = cWidths,
            viewportWidth = C_VIEWPORT,
            selectedIndex = 2,
            leadingPadding = C_LEADING,
            trailingPadding = C_TRAILING,
            tabGap = C_GAP,
        )
        val resolved = resolved(state)

        assertEquals(TabStripFit.EDGE_END, resolved.fit)
        assertEquals(60, resolved.offset)
        assertEquals(160, resolved.selectedLeft)
        assertEquals(220, resolved.selectedRight)
    }

    @Test
    fun `单签宽于视口 居中偏移落在两端之内落 CENTERED`() {
        val state = TabStripCenterResolver.resolve(
            tabWidths = listOf(250),
            viewportWidth = 180,
            selectedIndex = 0,
        )
        val resolved = resolved(state)

        assertEquals(TabStripFit.CENTERED, resolved.fit)
        assertEquals(35, resolved.offset)
        assertEquals(70, resolved.maxOffset)
    }

    // ─────────────────────────── 幂等与事件入口 ───────────────────────────

    @Test
    fun `同一输入两次解析逐字段一致 纯函数幂等`() {
        val first = resolved(TabStripCenterResolver.resolve(aWidths, A_VIEWPORT, selectedIndex = 1))
        val second = resolved(TabStripCenterResolver.resolve(aWidths, A_VIEWPORT, selectedIndex = 1))

        assertEquals(first, second)
    }

    @Test
    fun `reduce 事件入口与 resolve 同口径一致`() {
        val event = TabStripCenterEvent.Select(
            tabWidths = aWidths,
            viewportWidth = A_VIEWPORT,
            selectedIndex = 1,
        )
        val viaReduce = TabStripCenterResolver.reduce(
            TabStripCenterState.Rejected(TabStripCenterRejectReason.EMPTY_TABS, "上一态不留痕"),
            event,
        )
        val viaResolve = TabStripCenterResolver.resolve(
            tabWidths = aWidths,
            viewportWidth = A_VIEWPORT,
            selectedIndex = 1,
        )

        assertEquals(viaResolve, viaReduce)
    }

    @Test
    fun `拒绝态消息带入读取值 不空泛`() {
        val state = TabStripCenterResolver.resolve(
            tabWidths = listOf(100, -30, 100),
            viewportWidth = A_VIEWPORT,
            selectedIndex = 2,
        )

        val rejected = rejected(state)
        assertTrue(rejected.message.contains("-30"))
        assertTrue(rejected.message.isNotEmpty())
    }
}
