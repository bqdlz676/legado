package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HorizontalPageNavigator] 横排翻页导航纯 JVM 单测（只用 org.junit）。
 *
 * 覆盖：横排页表生成与相邻取页、翻页跨章边界、空章、极长章、横竖切换不串页。
 * 容量基线沿用 [HorizontalPaginationPlanTest]：版心宽 180px、字号 20px → 每行 9 字，
 * 每页 8 行；90 字切 2 页、300 字切 5 页。
 */
class HorizontalPageNavigatorTest {

    private fun paragraphs(count: Int): List<String> = listOf("山".repeat(count))

    private fun input(paragraphs: List<String>) = HorizontalPaginationPlan.PlanInput(
        title = "第一章 山居",
        paragraphs = paragraphs,
        fontSizePx = 20,
        lineRatioPerMille = 1000,
        segmentGapPx = 2,
        pageWidthPx = 180,
        paperHeightPx = 320,
        themeIndex = 0,
        markType = 0,
        glyphHeightPx = 20,
        strokeWidthPx = 2,
        nowMs = 1765123200000L,
    )

    private fun horizontal(count: Int): HorizontalPaginationPlan.PlanResult.Horizontal {
        val result = HorizontalPaginationPlan.plan(input(paragraphs(count)))
        assertTrue(result is HorizontalPaginationPlan.PlanResult.Horizontal)
        return result as HorizontalPaginationPlan.PlanResult.Horizontal
    }

    @Test
    fun `横排页表生成 绑定横排结果后首页在表内 向后翻取相邻页且区间相接`() {
        val plan = horizontal(90)
        val navigator = HorizontalPageNavigator()
        navigator.bind(plan)

        assertTrue(navigator.isHorizontal)
        assertEquals(2, navigator.pageCount)
        assertEquals(0, navigator.currentIndex)

        val first = requireNotNull(navigator.current()) { "当前页不应为空" }
        assertEquals(0, first.index)
        val body = paragraphs(90).joinToString("")
        assertEquals(body.substring(0, first.endOffset), navigator.sliceText(body, first))

        val second = requireNotNull(navigator.next()) { "下一页不应为空" }
        assertEquals(1, second.index)
        assertEquals(first.endOffset, second.startOffset)
        assertEquals(body.substring(second.startOffset, second.endOffset),
            navigator.sliceText(body, second))
    }

    @Test
    fun `翻页跨章 末页向后与首页向前均返回 null 序号不动不越界`() {
        val plan = horizontal(90)
        val navigator = HorizontalPageNavigator()
        navigator.bind(plan)

        assertTrue(navigator.canNext())
        assertFalse(navigator.canPrev())

        navigator.next()
        assertEquals(1, navigator.currentIndex)
        assertFalse(navigator.canNext())
        assertTrue(navigator.canPrev())
        assertNull(navigator.next())
        assertEquals(1, navigator.currentIndex)

        navigator.prev()
        assertEquals(0, navigator.currentIndex)
        assertFalse(navigator.canPrev())
        assertNull(navigator.prev())
        assertEquals(0, navigator.currentIndex)
    }

    @Test
    fun `空章 绑定空章态无页表 前后翻均 null 不崩`() {
        val result = HorizontalPaginationPlan.plan(input(emptyList()))
        assertTrue(result is HorizontalPaginationPlan.PlanResult.EmptyChapter)

        val navigator = HorizontalPageNavigator()
        navigator.bind(result)

        assertFalse(navigator.isHorizontal)
        assertEquals(0, navigator.pageCount)
        assertEquals(-1, navigator.currentIndex)
        assertNull(navigator.current())
        assertFalse(navigator.canPrev())
        assertFalse(navigator.canNext())
        assertNull(navigator.prev())
        assertNull(navigator.next())
    }

    @Test
    fun `极长章 三百字顺序翻完 末页区间覆盖全文且边界不再出页`() {
        val plan = horizontal(300)
        val navigator = HorizontalPageNavigator()
        navigator.bind(plan)

        assertEquals(5, navigator.pageCount)
        var page = requireNotNull(navigator.current()) { "当前页不应为空" }
        while (navigator.canNext()) {
            page = requireNotNull(navigator.next()) { "下一页不应为空" }
        }
        assertEquals(4, page.index)
        assertEquals(300, page.endOffset)
        assertNull(navigator.next())

        while (navigator.canPrev()) {
            navigator.prev()
        }
        assertEquals(0, navigator.currentIndex)
    }

    @Test
    fun `横竖切换不串页 横排翻到中间改绑非横排序号清空 再绑新横排回到首页不残留旧页`() {
        val firstPlan = horizontal(90)
        val navigator = HorizontalPageNavigator()
        navigator.bind(firstPlan)
        navigator.next()
        assertEquals(1, navigator.currentIndex)

        val vertical = HorizontalPaginationPlan.plan(input(listOf("短")))
        assertTrue(vertical is HorizontalPaginationPlan.PlanResult.NonHorizontal)
        navigator.bind(vertical)
        assertFalse(navigator.isHorizontal)
        assertEquals(-1, navigator.currentIndex)
        assertNull(navigator.current())

        val secondPlan = horizontal(300)
        navigator.bind(secondPlan)
        assertTrue(navigator.isHorizontal)
        assertEquals(0, navigator.currentIndex)
        assertEquals(0, requireNotNull(navigator.current()) { "当前页不应为空" }.index)
        assertEquals(5, navigator.pageCount)
    }
}
