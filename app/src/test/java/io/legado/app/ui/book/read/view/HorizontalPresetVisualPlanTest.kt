package io.legado.app.ui.book.read.view

import io.legado.app.ui.book.read.host.Preset
import io.legado.app.ui.book.read.host.PresetState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-258 [HorizontalPresetVisualPlan] 纯 JVM 单测：三态落点、内置默认兜底与行选中判定。
 * 断言全部给具体期望值；不依赖 View / Compose 运行时。
 */
class HorizontalPresetVisualPlanTest {

    private val presets = listOf(
        Preset(id = "p1", label = "舒适", fontPt = 16f, lineGap = 1.5f, marginPt = 12f, columns = 1),
        Preset(id = "p2", label = "疏朗", fontPt = 18f, lineGap = 1.8f, marginPt = 14f, columns = 2)
    )

    private fun noData() = PresetState(0f, 0f, 0f, 0, emptyList())

    private fun fallback() = PresetState(
        fontPt = 16f, lineGap = 1.5f, marginPt = 12f, columns = 1,
        presets = emptyList(), usingDefault = true
    )

    private fun ready() = PresetState(
        fontPt = 16f, lineGap = 1.5f, marginPt = 12f, columns = 1,
        presets = presets, usingDefault = false
    )

    @Test
    fun `无数据态落点为 DISABLED 入口禁用`() {
        val plan = HorizontalPresetVisualPlan.plan(noData(), applying = false)

        assertEquals(PresetRender.DISABLED, plan.render)
        assertFalse(plan.enabled)
        assertTrue(plan.rows.isEmpty())
    }

    @Test
    fun `无数据态排版参数归零`() {
        val plan = HorizontalPresetVisualPlan.plan(noData(), applying = false)

        assertEquals(0f, plan.fontPt, 0.0001f)
        assertEquals(0f, plan.lineGap, 0.0001f)
        assertEquals(0f, plan.marginPt, 0.0001f)
        assertEquals(1, plan.columns)
    }

    @Test
    fun `预设缺失回退内置默认 展示使用默认标记`() {
        val plan = HorizontalPresetVisualPlan.plan(fallback(), applying = false)

        assertEquals(PresetRender.READY, plan.render)
        assertTrue(plan.showDefaultBadge)
        assertEquals(1, plan.rows.size)
    }

    @Test
    fun `兜底行 id 与展示名固定 且选中`() {
        val plan = HorizontalPresetVisualPlan.plan(fallback(), applying = false)
        val row = plan.rows.first()

        assertEquals(HorizontalPresetVisualPlan.DEFAULT_ROW_ID, row.id)
        assertEquals("built-in-default", row.id)
        assertEquals(HorizontalPresetVisualPlan.DEFAULT_ROW_LABEL, row.label)
        assertEquals("使用默认", row.label)
        assertTrue(row.selected)
    }

    @Test
    fun `兜底态栏数保底为 1`() {
        val plan = HorizontalPresetVisualPlan.plan(fallback(), applying = false)

        assertEquals(1, plan.columns)
    }

    @Test
    fun `READY 行数量与宿主预设列表一致`() {
        val plan = HorizontalPresetVisualPlan.plan(ready(), applying = false)

        assertEquals(PresetRender.READY, plan.render)
        assertEquals(2, plan.rows.size)
    }

    @Test
    fun `四参数全等的预设行判定为选中`() {
        val plan = HorizontalPresetVisualPlan.plan(ready(), applying = false)

        assertTrue(plan.rows.first { it.id == "p1" }.selected)
    }

    @Test
    fun `参数不符的预设行未选中`() {
        val plan = HorizontalPresetVisualPlan.plan(ready(), applying = false)

        assertFalse(plan.rows.first { it.id == "p2" }.selected)
    }

    @Test
    fun `应用中落点为 SKELETON 入口禁用`() {
        val plan = HorizontalPresetVisualPlan.plan(ready(), applying = true)

        assertEquals(PresetRender.SKELETON, plan.render)
        assertFalse(plan.enabled)
    }

    @Test
    fun `失败态落点为 FAILURE 登记原因`() {
        val failure = ready().copy(error = "预设 p9 未找到，已保留当前排版")
        val plan = HorizontalPresetVisualPlan.plan(failure, applying = false)

        assertEquals(PresetRender.FAILURE, plan.render)
        assertEquals("预设 p9 未找到，已保留当前排版", plan.errorText)
    }

    @Test
    fun `失败态保留当前排版参数`() {
        val failure = ready().copy(error = "应用失败")
        val plan = HorizontalPresetVisualPlan.plan(failure, applying = false)

        assertEquals(16f, plan.fontPt, 0.0001f)
        assertEquals(1.5f, plan.lineGap, 0.0001f)
        assertEquals(12f, plan.marginPt, 0.0001f)
        assertEquals(1, plan.columns)
    }

    @Test
    fun `失败态保留已有预设行`() {
        val failure = ready().copy(error = "应用失败")
        val plan = HorizontalPresetVisualPlan.plan(failure, applying = false)

        assertEquals(2, plan.rows.size)
    }

    @Test
    fun `失败原因空白兜底为预设应用失败`() {
        val failure = ready().copy(error = "  ")
        val plan = HorizontalPresetVisualPlan.plan(failure, applying = false)

        assertEquals(HorizontalPresetVisualPlan.FALLBACK_ERROR, plan.errorText)
        assertEquals("预设应用失败", plan.errorText)
    }

    @Test
    fun `零栏或负栏在排布层保底为 1`() {
        val zeroColumns = ready().copy(columns = 0)
        val negativeColumns = ready().copy(columns = -3)

        assertEquals(1, HorizontalPresetVisualPlan.plan(zeroColumns, false).columns)
        assertEquals(1, HorizontalPresetVisualPlan.plan(negativeColumns, false).columns)
    }

    @Test
    fun `宿主预设非空时不展示使用默认标记`() {
        val plan = HorizontalPresetVisualPlan.plan(ready(), applying = false)

        assertFalse(plan.showDefaultBadge)
        assertNull(plan.errorText)
    }
}
