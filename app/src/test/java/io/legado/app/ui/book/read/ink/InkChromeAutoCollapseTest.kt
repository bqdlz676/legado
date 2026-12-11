package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 自适应页眉 / 页脚收起裁决纯函数单测（离线 JVM，不触 Android / Compose / 配置 / 状态 / 时钟）。
 *
 * 覆盖（W72）：
 *  - 正文够 → 两行都留（KEEP_BOTH）；
 *  - 不够 → 先收页脚（COLLAPSE_FOOTER）；
 *  - 收页脚仍不够 → 再收页眉（COLLAPSE_HEADER）；
 *  - 收到只剩正文仍不够 → NO_ROOM，两者都收，note 记「已到极限」，不抛异常；
 *  - 边界正好等于 `bodyMinLines` → 保留（≥ 判据）；
 *  - `bodyMinLines = 0` 与负值兜底：不崩、按 0 计；
 *  - 大字号 1.5 / 2.0 倍率档位；
 *  - 总开关 `autoCollapse=false`：现状行为 0 变化；
 *  - 非法输入归一（NaN / ±Inf / 负高度 / 行高非法）；纯函数幂等；
 *  - 与 `patch252-w61-floor/保底对照.csv` 288 行保底表抽 6 格交叉核对。
 *
 * 行高口径：`20sp × fontScale × LINE_HEIGHT_FACTOR(1.45)` → 1.0=29.0、1.3=37.7、
 * 1.5=43.5、2.0=58.0 dp/行。
 */
class InkChromeAutoCollapseTest {

    private val lineHeight10 = 20f * 1.0f * InkChromeMetrics.LINE_HEIGHT_FACTOR // 29.0
    private val lineHeight13 = 20f * 1.3f * InkChromeMetrics.LINE_HEIGHT_FACTOR // 37.7
    private val lineHeight15 = 20f * 1.5f * InkChromeMetrics.LINE_HEIGHT_FACTOR // 43.5
    private val lineHeight20 = 20f * 2.0f * InkChromeMetrics.LINE_HEIGHT_FACTOR // 58.0

    // ---- 三档主流程 ----

    @Test
    fun `正文够 两行都保留 KEEP_BOTH`() {
        val plan = InkChromeAutoCollapse.autoCollapsePlan(
            viewHeightDp = 600f,
            headerRowsDp = 29.4f,
            footerRowsDp = 33.4f,
            bodyMinLines = 12,
            lineHeightDp = lineHeight10,
            autoCollapse = true,
        )
        assertTrue(plan.footerVisible)
        assertTrue(plan.headerVisible)
        assertEquals(InkChromeAutoCollapse.CollapseReason.KEEP_BOTH, plan.reason)
        assertEquals(18.524f, plan.bodyLinesFitted, 0.01f)
    }

    @Test
    fun `不够 先收页脚 COLLAPSE_FOOTER 页眉保留`() {
        // H=560 / 1.3 倍率：两行都留 11.43 行 <12；页脚离栏 6dp 后 13.78 行 ≥12。
        val plan = InkChromeAutoCollapse.autoCollapsePlan(
            viewHeightDp = 560f,
            headerRowsDp = 34.62f,
            footerRowsDp = 94.62f,
            bodyMinLines = 12,
            lineHeightDp = lineHeight13,
            autoCollapse = true,
        )
        assertFalse(plan.footerVisible)
        assertTrue(plan.headerVisible)
        assertEquals(InkChromeAutoCollapse.CollapseReason.COLLAPSE_FOOTER, plan.reason)
        assertEquals(13.777f, plan.bodyLinesFitted, 0.01f)
    }

    @Test
    fun `收页脚仍不够 再收页眉 COLLAPSE_HEADER`() {
        // H=470 / 1.3 倍率：收页脚后 11.25 行 <12；页眉一并收起后 12.31 行 ≥12。
        val plan = InkChromeAutoCollapse.autoCollapsePlan(
            viewHeightDp = 470f,
            headerRowsDp = 40f,
            footerRowsDp = 90f,
            bodyMinLines = 12,
            lineHeightDp = lineHeight13,
            autoCollapse = true,
        )
        assertFalse(plan.footerVisible)
        assertFalse(plan.headerVisible)
        assertEquals(InkChromeAutoCollapse.CollapseReason.COLLAPSE_HEADER, plan.reason)
        assertEquals(12.308f, plan.bodyLinesFitted, 0.01f)
    }

    @Test
    fun `收到只剩正文仍不够 NO_ROOM 两者都收且不抛异常`() {
        // H=160 压力档：页眉页脚全收后 5.31 行 <12。
        val plan = InkChromeAutoCollapse.autoCollapsePlan(
            viewHeightDp = 160f,
            headerRowsDp = 25.05f,
            footerRowsDp = 85.05f,
            bodyMinLines = 12,
            lineHeightDp = lineHeight10,
            autoCollapse = true,
        )
        assertFalse(plan.footerVisible)
        assertFalse(plan.headerVisible)
        assertEquals(InkChromeAutoCollapse.CollapseReason.NO_ROOM, plan.reason)
        assertTrue(plan.note.contains("已到极限"))
        assertEquals(5.310f, plan.bodyLinesFitted, 0.01f)
    }

    // ---- 边界与兜底 ----

    @Test
    fun `边界正好等于 bodyMinLines 判据为保留 KEEP_BOTH`() {
        // 可用高正好 12 × 29.0 = 348.0dp → 12.0 行，≥ 判据保留。
        val plan = InkChromeAutoCollapse.autoCollapsePlan(
            viewHeightDp = 400f,
            headerRowsDp = 20f,
            footerRowsDp = 32f,
            bodyMinLines = 12,
            lineHeightDp = lineHeight10,
            autoCollapse = true,
        )
        assertTrue(plan.footerVisible)
        assertTrue(plan.headerVisible)
        assertEquals(InkChromeAutoCollapse.CollapseReason.KEEP_BOTH, plan.reason)
        assertEquals(12.0f, plan.bodyLinesFitted, 0.001f)
    }

    @Test
    fun `bodyMinLines 为 0 无收起需求 KEEP_BOTH`() {
        val plan = InkChromeAutoCollapse.autoCollapsePlan(
            viewHeightDp = 10f,
            headerRowsDp = 25f,
            footerRowsDp = 85f,
            bodyMinLines = 0,
            lineHeightDp = lineHeight10,
            autoCollapse = true,
        )
        assertTrue(plan.footerVisible)
        assertTrue(plan.headerVisible)
        assertEquals(InkChromeAutoCollapse.CollapseReason.KEEP_BOTH, plan.reason)
    }

    @Test
    fun `bodyMinLines 负值兜底按 0 计 不崩`() {
        val plan = InkChromeAutoCollapse.autoCollapsePlan(
            viewHeightDp = 10f,
            headerRowsDp = 25f,
            footerRowsDp = 85f,
            bodyMinLines = -3,
            lineHeightDp = lineHeight10,
            autoCollapse = true,
        )
        assertTrue(plan.footerVisible)
        assertTrue(plan.headerVisible)
        assertEquals(InkChromeAutoCollapse.CollapseReason.KEEP_BOTH, plan.reason)
    }

    // ---- 大字号档位 ----

    @Test
    fun `1_5 倍率大字号档位 仍到极限 NO_ROOM`() {
        // H=480 / 1.5：全收后 10.90 行 <12。
        val plan = InkChromeAutoCollapse.autoCollapsePlan(
            viewHeightDp = 480f,
            headerRowsDp = 31.575f,
            footerRowsDp = 91.575f,
            bodyMinLines = 12,
            lineHeightDp = lineHeight15,
            autoCollapse = true,
        )
        assertEquals(InkChromeAutoCollapse.CollapseReason.NO_ROOM, plan.reason)
        assertFalse(plan.footerVisible)
        assertFalse(plan.headerVisible)
        assertEquals(10.897f, plan.bodyLinesFitted, 0.01f)
    }

    @Test
    fun `2_0 倍率大字号档位 全收后仍不足 NO_ROOM`() {
        // H=600 / 2.0：全收后 10.24 行 <12。
        val plan = InkChromeAutoCollapse.autoCollapsePlan(
            viewHeightDp = 600f,
            headerRowsDp = 29.4f,
            footerRowsDp = 33.4f,
            bodyMinLines = 12,
            lineHeightDp = lineHeight20,
            autoCollapse = true,
        )
        assertEquals(InkChromeAutoCollapse.CollapseReason.NO_ROOM, plan.reason)
        assertEquals(10.241f, plan.bodyLinesFitted, 0.01f)
    }

    // ---- 开关默认关闭 ----

    @Test
    fun `autoCollapse 默认关闭 再小的屏也保留两行 现状不变`() {
        val plan = InkChromeAutoCollapse.autoCollapsePlan(
            viewHeightDp = 160f,
            headerRowsDp = 25.05f,
            footerRowsDp = 85.05f,
            bodyMinLines = 12,
            lineHeightDp = lineHeight10,
            // autoCollapse 缺省 false，不显式传
        )
        assertTrue(plan.footerVisible)
        assertTrue(plan.headerVisible)
        assertEquals(InkChromeAutoCollapse.CollapseReason.KEEP_BOTH, plan.reason)
        assertTrue(plan.note.contains("autoCollapse=false"))
    }

    // ---- 非法输入归一 + 幂等 ----

    @Test
    fun `NaN 正负无穷 负高度 行高非法 归一不崩 行数非负`() {
        val plan = InkChromeAutoCollapse.autoCollapsePlan(
            viewHeightDp = Float.NaN,
            headerRowsDp = Float.POSITIVE_INFINITY,
            footerRowsDp = -85f,
            bodyMinLines = 12,
            lineHeightDp = Float.NEGATIVE_INFINITY,
            autoCollapse = true,
        )
        assertEquals(InkChromeAutoCollapse.CollapseReason.NO_ROOM, plan.reason)
        assertTrue(plan.bodyLinesFitted >= 0f)
    }

    @Test
    fun `纯函数幂等 同入参两次裁决结果逐字段相等`() {
        val a = InkChromeAutoCollapse.autoCollapsePlan(
            viewHeightDp = 240f,
            headerRowsDp = 34.62f,
            footerRowsDp = 94.62f,
            bodyMinLines = 14,
            lineHeightDp = lineHeight13,
            autoCollapse = true,
        )
        val b = InkChromeAutoCollapse.autoCollapsePlan(
            viewHeightDp = 240f,
            headerRowsDp = 34.62f,
            footerRowsDp = 94.62f,
            bodyMinLines = 14,
            lineHeightDp = lineHeight13,
            autoCollapse = true,
        )
        assertEquals(a, b)
    }

    // ---- 保底对照表交叉核对（6 格，阈值 14 行） ----

    /**
     * 抽 6 格：mainstream 达标 2 格（R112 / R115）、edge 不足 2 格（R38 / R63）、
     * stress 不足 2 格（R01 / R03）。表口径 `below_min_readable = lines_fit_145 < 14`；
     * 函数口径 `footerHidden = footerVisible=false`（任一收起档）。两侧集合应一致。
     */
    @Test
    fun `保底表交叉核对 6 格 函数收起裁决与表行数不足标记一致`() {
        val cases = listOf(
            CrossCase("R112", 480f, 29.4f, 29.4f, lineHeight10, false,
                InkChromeAutoCollapse.CollapseReason.KEEP_BOTH),
            CrossCase("R115", 480f, 29.4f, 33.4f, lineHeight10, false,
                InkChromeAutoCollapse.CollapseReason.KEEP_BOTH),
            CrossCase("R38", 240f, 34.62f, 94.62f, lineHeight13, true,
                InkChromeAutoCollapse.CollapseReason.NO_ROOM),
            CrossCase("R63", 240f, 35.925f, 95.925f, lineHeight15, true,
                InkChromeAutoCollapse.CollapseReason.NO_ROOM),
            CrossCase("R01", 160f, 25.05f, 85.05f, lineHeight10, true,
                InkChromeAutoCollapse.CollapseReason.NO_ROOM),
            CrossCase("R03", 160f, 31.575f, 91.575f, lineHeight15, true,
                InkChromeAutoCollapse.CollapseReason.NO_ROOM),
        )
        assertEquals(6, cases.size)
        for (c in cases) {
            val plan = InkChromeAutoCollapse.autoCollapsePlan(
                viewHeightDp = c.viewHeightDp,
                headerRowsDp = c.headerRowsDp,
                footerRowsDp = c.footerRowsDp,
                bodyMinLines = 14,
                lineHeightDp = c.lineHeightDp,
                autoCollapse = true,
            )
            assertEquals("${c.rowId} reason", c.expectedReason, plan.reason)
            assertEquals("${c.rowId} footerHidden 与表 below14 一致",
                c.tableBelow14, !plan.footerVisible)
        }
    }

    private data class CrossCase(
        val rowId: String,
        val viewHeightDp: Float,
        val headerRowsDp: Float,
        val footerRowsDp: Float,
        val lineHeightDp: Float,
        val tableBelow14: Boolean,
        val expectedReason: InkChromeAutoCollapse.CollapseReason,
    )
}
