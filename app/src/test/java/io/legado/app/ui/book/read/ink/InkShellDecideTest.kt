package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 壳层纯裁决单测（阶段三 W79，离线 JVM；不构造 Compose / Android / 状态句柄）。
 *
 * 覆盖：
 *  - 气泡三路由各 3 条：requestBubble / onCenterTap / dismissBubble（含非法锚点、
 *    空操作幂等等边界迁移）；
 *  - 镜像清理清单：翻页 / 外部关闭 / 正常路径各 1 条，断言清单项名具体到 [InkShellDecide.CleanItem]；
 *  - 槽宽表回落：不可用 → 空表、可用 → 原表各 1 条；
 *  - `autoCollapsePlan` 四档阈值与 W82 视口矩阵对齐：KEEP_BOTH ≥466.8dp、
 *    COLLAPSE_FOOTER ≥383.4dp、COLLAPSE_HEADER ≥354.0dp、NO_ROOM <354.0dp（±0.5dp 容差）。
 *
 * 阈值口径（对齐 `patch252-w82-viewport/视口矩阵.csv`）：页眉实占 29.4dp、页脚实占 89.4dp、
 * 正文行高 29.0dp（20sp × 1.0 × 1.45）、保底 12 行；页脚收起占位 6dp、页眉收起占位 0dp。
 */
class InkShellDecideTest {

    private companion object {
        /** 页眉实占 dp（W82 矩阵 1.0 倍率档）。 */
        const val HEADER_ROWS_DP: Float = 29.4f

        /** 页脚实占 dp（接栏展开口径，含 66dp 下边距）。 */
        const val FOOTER_ROWS_DP: Float = 89.4f

        /** 正文单行高 dp：20sp × 1.0 × 1.45。 */
        val LINE_HEIGHT_DP: Float = 20f * 1.0f * InkChromeMetrics.LINE_HEIGHT_FACTOR

        /** 保底可见行数（W82 口径）。 */
        const val MIN_LINES: Int = 12
    }

    // ── 1. requestBubble 路由（3 条）─────────────────────────────────────

    @Test
    fun `requestBubble 空态有效锚点 气泡可见 锚点落定`() {
        val route = InkShellDecide.requestBubble(InkShellDecide.BubbleMirror.Empty, anchorToken = 7)
        assertTrue(route.allowed)
        val visible = route.next as InkShellDecide.BubbleMirror.Visible
        assertEquals(7, visible.anchorToken)
    }

    @Test
    fun `requestBubble 已可见重复请求 锚点刷新 仍只有一个气泡`() {
        val first = InkShellDecide.BubbleMirror.Visible(anchorToken = 3)
        val route = InkShellDecide.requestBubble(first, anchorToken = 9)
        assertTrue(route.allowed)
        // 重复 request 只换锚点：下一态仍是单个 Visible，不叠第二个气泡。
        val visible = route.next as InkShellDecide.BubbleMirror.Visible
        assertEquals(9, visible.anchorToken)
    }

    @Test
    fun `requestBubble 非法负锚点 拒绝 状态保持不变`() {
        val current = InkShellDecide.BubbleMirror.Visible(anchorToken = 3)
        val route = InkShellDecide.requestBubble(current, anchorToken = -1)
        assertFalse(route.allowed)
        assertEquals(current, route.next)
    }

    // ── 2. onCenterTap 路由（3 条）───────────────────────────────────────

    @Test
    fun `onCenterTap 命中 出气泡`() {
        val route = InkShellDecide.onCenterTap(
            InkShellDecide.BubbleMirror.Empty,
            anchorToken = 12,
        )
        assertTrue(route.allowed)
        val visible = route.next as InkShellDecide.BubbleMirror.Visible
        assertEquals(12, visible.anchorToken)
    }

    @Test
    fun `onCenterTap 点空白 可见态关闭落到空态`() {
        val current = InkShellDecide.BubbleMirror.Visible(anchorToken = 5)
        val route = InkShellDecide.onCenterTap(current, anchorToken = null)
        assertTrue(route.allowed)
        assertEquals(InkShellDecide.BubbleMirror.Empty, route.next)
    }

    @Test
    fun `onCenterTap 空态点空白 幂等空操作 仍空态`() {
        val route = InkShellDecide.onCenterTap(
            InkShellDecide.BubbleMirror.Empty,
            anchorToken = null,
        )
        assertTrue(route.allowed)
        assertEquals(InkShellDecide.BubbleMirror.Empty, route.next)
    }

    // ── 3. dismissBubble 路由（3 条）───────────────────────────────────────

    @Test
    fun `dismissBubble 可见态关闭 落到空态`() {
        val current = InkShellDecide.BubbleMirror.Visible(anchorToken = 5)
        val route = InkShellDecide.dismissBubble(current)
        assertTrue(route.allowed)
        assertEquals(InkShellDecide.BubbleMirror.Empty, route.next)
    }

    @Test
    fun `dismissBubble 空态关闭不存在的气泡 幂等空操作`() {
        val route = InkShellDecide.dismissBubble(InkShellDecide.BubbleMirror.Empty)
        assertTrue(route.allowed)
        assertEquals(InkShellDecide.BubbleMirror.Empty, route.next)
    }

    @Test
    fun `dismissBubble 连续两次关闭 终态空态 不报错`() {
        val first = InkShellDecide.dismissBubble(InkShellDecide.BubbleMirror.Visible(anchorToken = 5))
        val second = InkShellDecide.dismissBubble(first.next)
        assertTrue(second.allowed)
        assertEquals(InkShellDecide.BubbleMirror.Empty, second.next)
    }

    // ── 4. 镜像清理清单（3 条）────────────────────────────────────────────

    @Test
    fun `翻页触发 清理清单只含 BUBBLE_ANCHOR`() {
        val items = InkShellDecide.cleanupFor(InkShellDecide.CleanupTrigger.PAGE_TURN)
        assertEquals(setOf(InkShellDecide.CleanItem.BUBBLE_ANCHOR), items)
        assertTrue(items.contains(InkShellDecide.CleanItem.BUBBLE_ANCHOR))
    }

    @Test
    fun `外部关闭触发 清理清单只含 BUBBLE_ANCHOR`() {
        val items = InkShellDecide.cleanupFor(InkShellDecide.CleanupTrigger.EXTERNAL_CLOSE)
        assertEquals(setOf(InkShellDecide.CleanItem.BUBBLE_ANCHOR), items)
    }

    @Test
    fun `正常路径 内容非空 清理清单为空`() {
        val items = InkShellDecide.cleanupFor(InkShellDecide.CleanupTrigger.NORMAL)
        assertTrue(items.isEmpty())
    }

    // ── 5. 槽宽表回落（2 条）─────────────────────────────────────────────

    @Test
    fun `槽宽表不可用 回落空表 不按行宽均分兜底`() {
        val raw = listOf(256f, 256f, 256f, 256f, 256f, 256f)
        val resolved = InkShellDecide.slotWidthsOrEmpty(raw, usable = false)
        assertTrue(resolved.isEmpty())
    }

    @Test
    fun `槽宽表可用 原样返回六槽净宽表`() {
        val raw = listOf(256f, 256f, 256f, 256f, 256f, 256f)
        val resolved = InkShellDecide.slotWidthsOrEmpty(raw, usable = true)
        assertEquals(raw, resolved)
    }

    // ── 6. 四档阈值对齐 W82（4 条，±0.5dp 容差）──────────────────────────

    @Test
    fun `KEEP_BOTH 阈值 466_8dp 整档保留两行 略低一档落收页脚`() {
        val keep = planAt(466.8f)
        assertEquals(InkChromeAutoCollapse.CollapseReason.KEEP_BOTH, keep.reason)
        assertTrue(keep.headerVisible)
        assertTrue(keep.footerVisible)

        // 466.8 − 0.5 = 466.3dp：两行都留不足 12 行，页脚离栏 6dp 后达标。
        val footerOnly = planAt(466.3f)
        assertEquals(InkChromeAutoCollapse.CollapseReason.COLLAPSE_FOOTER, footerOnly.reason)
        assertTrue(footerOnly.headerVisible)
        assertFalse(footerOnly.footerVisible)
    }

    @Test
    fun `COLLAPSE_FOOTER 阈值 383_4dp 只收页脚 略低一档落收页眉`() {
        val footerOnly = planAt(383.4f)
        assertEquals(InkChromeAutoCollapse.CollapseReason.COLLAPSE_FOOTER, footerOnly.reason)
        assertTrue(footerOnly.headerVisible)
        assertFalse(footerOnly.footerVisible)

        // 383.4 − 0.5 = 382.9dp：收页脚后仍不足，页眉一并收起。
        val both = planAt(382.9f)
        assertEquals(InkChromeAutoCollapse.CollapseReason.COLLAPSE_HEADER, both.reason)
        assertFalse(both.headerVisible)
        assertFalse(both.footerVisible)
    }

    @Test
    fun `COLLAPSE_HEADER 阈值 354_0dp 页眉页脚都收 略低一档到极限 NO_ROOM`() {
        val both = planAt(354.0f)
        assertEquals(InkChromeAutoCollapse.CollapseReason.COLLAPSE_HEADER, both.reason)
        assertFalse(both.headerVisible)
        assertFalse(both.footerVisible)

        // 354.0 − 0.5 = 353.5dp：全收后仍不足 12 行 → NO_ROOM。
        val noRoom = planAt(353.5f)
        assertEquals(InkChromeAutoCollapse.CollapseReason.NO_ROOM, noRoom.reason)
        assertFalse(noRoom.headerVisible)
        assertFalse(noRoom.footerVisible)
    }

    @Test
    fun `NO_ROOM 阈值以下 两者都收 不抛异常`() {
        val noRoom = planAt(300f)
        assertEquals(InkChromeAutoCollapse.CollapseReason.NO_ROOM, noRoom.reason)
        assertFalse(noRoom.headerVisible)
        assertFalse(noRoom.footerVisible)
        assertTrue(noRoom.note.contains("已到极限"))
    }

    /** 按 W82 口径干跑一档裁决（开关打开）。 */
    private fun planAt(viewHeightDp: Float): InkChromeAutoCollapse.ChromeCollapsePlan =
        InkChromeAutoCollapse.autoCollapsePlan(
            viewHeightDp = viewHeightDp,
            headerRowsDp = HEADER_ROWS_DP,
            footerRowsDp = FOOTER_ROWS_DP,
            bodyMinLines = MIN_LINES,
            lineHeightDp = LINE_HEIGHT_DP,
            autoCollapse = true,
        )
}
