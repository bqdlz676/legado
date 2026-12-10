package io.legado.app.ui.book.read.view

import io.legado.app.ui.book.read.host.HighlightHost2State
import io.legado.app.ui.book.read.host.HighlightPaintParams
import io.legado.app.ui.book.read.host.HighlightStyle2
import kotlin.ranges.LongRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-260 [HighlightVisualPlan] 纯 JVM 单测：三态落点、五样式 chip 与绘制参数透传。
 * 断言全部给具体期望值；不依赖 View / Compose 运行时。
 */
class HighlightVisualPlanTest {

    private fun state(
        ranges: List<LongRange>,
        style: HighlightStyle2 = HighlightStyle2.QUILL,
        alpha: Float = 0.2f,
        corner: Float = 6f,
        stroke: Float = 1.5f,
        error: String? = null
    ) = HighlightHost2State(
        ranges = ranges,
        style = style,
        paint = HighlightPaintParams(alpha, corner, stroke),
        error = error
    )

    @Test
    fun `空区间落点为 EMPTY 面板禁用`() {
        val plan = HighlightVisualPlan.plan(state(emptyList()), applying = false)

        assertEquals(HighlightRender.EMPTY, plan.render)
        assertFalse(plan.enabled)
    }

    @Test
    fun `EMPTY 区间计数为 0`() {
        val plan = HighlightVisualPlan.plan(state(emptyList()), applying = false)

        assertEquals(0, plan.rangeCount)
        assertTrue(plan.ranges.isEmpty())
    }

    @Test
    fun `应用中落点为 SKELETON`() {
        val plan = HighlightVisualPlan.plan(
            state(listOf(10L..20L), style = HighlightStyle2.GOLD),
            applying = true
        )

        assertEquals(HighlightRender.SKELETON, plan.render)
        assertFalse(plan.enabled)
    }

    @Test
    fun `失败态落点为 FAILURE 登记原因`() {
        val plan = HighlightVisualPlan.plan(
            state(listOf(10L..20L), error = "高亮区间非法：-1..5"),
            applying = false
        )

        assertEquals(HighlightRender.FAILURE, plan.render)
        assertEquals("高亮区间非法：-1..5", plan.errorText)
    }

    @Test
    fun `已载态落点为 READY 面板可用`() {
        val plan = HighlightVisualPlan.plan(state(listOf(10L..20L)), applying = false)

        assertEquals(HighlightRender.READY, plan.render)
        assertTrue(plan.enabled)
    }

    @Test
    fun `chip 数量固定为五种样式`() {
        val plan = HighlightVisualPlan.plan(state(listOf(10L..20L)), applying = false)

        assertEquals(5, plan.chips.size)
    }

    @Test
    fun `active chip 对应当前样式`() {
        val plan = HighlightVisualPlan.plan(
            state(listOf(10L..20L), style = HighlightStyle2.CINNABAR),
            applying = false
        )

        val active = plan.chips.filter { it.active }
        assertEquals(1, active.size)
        assertEquals(HighlightStyle2.CINNABAR, active.first().style)
    }

    @Test
    fun `区间列表原样透传不重排`() {
        val ranges = listOf(30L..40L, 10L..20L)
        val plan = HighlightVisualPlan.plan(state(ranges), applying = false)

        assertEquals(2, plan.rangeCount)
        assertEquals(ranges, plan.ranges)
    }

    @Test
    fun `填充透明度从主题快照透传`() {
        val plan = HighlightVisualPlan.plan(
            state(listOf(10L..20L), alpha = 0.35f),
            applying = false
        )

        assertEquals(0.35f, plan.alpha, 0.0001f)
    }

    @Test
    fun `圆角 dp 从主题快照透传`() {
        val plan = HighlightVisualPlan.plan(
            state(listOf(10L..20L), corner = 8.5f),
            applying = false
        )

        assertEquals(8.5f, plan.cornerRadiusDp, 0.0001f)
    }

    @Test
    fun `笔触宽 dp 从主题快照透传`() {
        val plan = HighlightVisualPlan.plan(
            state(listOf(10L..20L), stroke = 2.25f),
            applying = false
        )

        assertEquals(2.25f, plan.strokeWidthDp, 0.0001f)
    }

    @Test
    fun `五样式展示名映射固定`() {
        assertEquals("簪毫", HighlightVisualPlan.label(HighlightStyle2.QUILL))
        assertEquals("朱砂", HighlightVisualPlan.label(HighlightStyle2.CINNABAR))
        assertEquals("泥金", HighlightVisualPlan.label(HighlightStyle2.GOLD))
        assertEquals("水墨", HighlightVisualPlan.label(HighlightStyle2.INK_WASH))
        assertEquals("下划线", HighlightVisualPlan.label(HighlightStyle2.UNDERLINE))
    }

    @Test
    fun `失败原因空白兜底为高亮应用失败`() {
        val plan = HighlightVisualPlan.plan(
            state(listOf(10L..20L), error = "  "),
            applying = false
        )

        assertEquals(HighlightVisualPlan.FALLBACK_ERROR, plan.errorText)
        assertEquals("高亮应用失败", plan.errorText)
    }

    @Test
    fun `失败态保留已有高亮区间`() {
        val ranges = listOf(10L..20L, 50L..60L)
        val plan = HighlightVisualPlan.plan(
            state(ranges, error = "高亮区间非法：-1..5"),
            applying = false
        )

        assertEquals(ranges, plan.ranges)
        assertEquals(2, plan.rangeCount)
    }

    @Test
    fun `空区间即使标记应用中仍落 EMPTY`() {
        val plan = HighlightVisualPlan.plan(state(emptyList()), applying = true)

        assertEquals(HighlightRender.EMPTY, plan.render)
        assertEquals(0, plan.rangeCount)
    }
}
