package io.legado.app.ui.book.read.view

import io.legado.app.ui.book.read.host.Mode
import io.legado.app.ui.book.read.host.PageModeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-110 [PageModeVisualPlan] 纯 JVM 单测：三态落点、文案与槽位决策。
 * 断言全部给具体期望值；不依赖 View / Compose 运行时。
 */
class PageModeVisualPlanTest {

    private fun noData() = PageModeState(Mode.Vertical, 0, 0, null)

    private fun ready() = PageModeState(Mode.Vertical, verticalPageCount = 12, horizontalPageCount = 7, error = null)

    private fun failure() = PageModeState(Mode.Horizontal, 3, 5, "偏移越界")

    @Test
    fun `无数据态落点为 DISABLED 控件禁用`() {
        val plan = PageModeVisualPlan.plan(noData(), converting = false)

        assertEquals(PageModeRender.DISABLED, plan.render)
        assertFalse(plan.enabled)
    }

    @Test
    fun `无数据态双侧页数归零标签为零页`() {
        val plan = PageModeVisualPlan.plan(noData(), converting = false)

        assertEquals(0, plan.verticalPages)
        assertEquals(0, plan.horizontalPages)
        assertEquals("竖排 · 0 页", plan.verticalLabel)
        assertEquals("横排 · 0 页", plan.horizontalLabel)
    }

    @Test
    fun `无数据态无 banner 无 toast`() {
        val plan = PageModeVisualPlan.plan(noData(), converting = false)

        assertEquals("", plan.bannerText)
        assertNull(plan.toastText)
    }

    @Test
    fun `已载态落点为 READY 控件可用`() {
        val plan = PageModeVisualPlan.plan(ready(), converting = false)

        assertEquals(PageModeRender.READY, plan.render)
        assertTrue(plan.enabled)
    }

    @Test
    fun `READY 竖排标签携带纵向页数`() {
        val plan = PageModeVisualPlan.plan(ready(), converting = false)

        assertEquals(12, plan.verticalPages)
        assertEquals("竖排 · 12 页", plan.verticalLabel)
    }

    @Test
    fun `READY 横排标签携带横向页数`() {
        val plan = PageModeVisualPlan.plan(ready(), converting = false)

        assertEquals(7, plan.horizontalPages)
        assertEquals("横排 · 7 页", plan.horizontalLabel)
    }

    @Test
    fun `换算中落点为 SKELETON 控件禁用`() {
        val plan = PageModeVisualPlan.plan(ready(), converting = true)

        assertEquals(PageModeRender.SKELETON, plan.render)
        assertFalse(plan.enabled)
    }

    @Test
    fun `骨架槽位数固定为 2 对应竖横两个按钮`() {
        val plan = PageModeVisualPlan.plan(ready(), converting = true)

        assertEquals(PageModeVisualPlan.SKELETON_SLOTS, plan.skeletonSlots)
        assertEquals(2, plan.skeletonSlots)
    }

    @Test
    fun `失败态落点为 FAILURE 控件禁用`() {
        val plan = PageModeVisualPlan.plan(failure(), converting = false)

        assertEquals(PageModeRender.FAILURE, plan.render)
        assertFalse(plan.enabled)
    }

    @Test
    fun `失败态 banner 固定为章节开头提示`() {
        val plan = PageModeVisualPlan.plan(failure(), converting = false)

        assertEquals(PageModeVisualPlan.FAILURE_BANNER, plan.bannerText)
        assertEquals("已回到章节开头", plan.bannerText)
    }

    @Test
    fun `失败态 toast 文案登记明确原因`() {
        val plan = PageModeVisualPlan.plan(failure(), converting = false)

        assertEquals("偏移越界", plan.toastText)
    }

    @Test
    fun `失败原因空白兜底为位置换算失败`() {
        val blankReason = PageModeState(Mode.Vertical, 2, 2, "   ")
        val plan = PageModeVisualPlan.plan(blankReason, converting = false)

        assertEquals(PageModeRender.FAILURE, plan.render)
        assertEquals(PageModeVisualPlan.FALLBACK_ERROR, plan.toastText)
        assertEquals("位置换算失败", plan.toastText)
    }

    @Test
    fun `失败态优先于换算中标记 不被骨架覆盖`() {
        val plan = PageModeVisualPlan.plan(failure(), converting = true)

        assertEquals(PageModeRender.FAILURE, plan.render)
        assertEquals("偏移越界", plan.toastText)
    }

    @Test
    fun `无数据态优先于换算中标记`() {
        val plan = PageModeVisualPlan.plan(noData(), converting = true)

        assertEquals(PageModeRender.DISABLED, plan.render)
        assertFalse(plan.enabled)
    }

    @Test
    fun `当前模式原样保留到 activeMode`() {
        val vertical = PageModeVisualPlan.plan(ready(), converting = false)
        val horizontal = PageModeVisualPlan.plan(failure(), converting = false)

        assertEquals(Mode.Vertical, vertical.activeMode)
        assertEquals(Mode.Horizontal, horizontal.activeMode)
    }
}
