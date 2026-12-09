package io.legado.app.core.compute

import io.legado.app.core.host.htheme.ThemeResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HorizontalPaginationPlan] 横排分页编排纯 JVM 单测（只用 org.junit）。
 *
 * 覆盖：横排单页、跨页、极短章、极长章、空章、主题切换，外加非横排待定与预设缺参两条边界。
 * 容量基线：版心宽 180px、字号 20px → 每行 9 字；单倍行距行高 20px，页内可用高 166px
 * → 每页 8 行。改坏折算或装箱口径，对应页号 / 区间断言会红。
 */
class HorizontalPaginationPlanTest {

    private fun paragraphs(count: Int): List<String> =
        listOf("山".repeat(count))

    private fun input(
        paragraphs: List<String>,
        theme: Int = 0,
        width: Int = 180,
        fontSize: Int = 20,
        title: String = "第一章 山居",
        nowMs: Long = 1765123200000L,
    ) = HorizontalPaginationPlan.PlanInput(
        title = title,
        paragraphs = paragraphs,
        fontSizePx = fontSize,
        lineRatioPerMille = 1000,
        segmentGapPx = 2,
        pageWidthPx = width,
        paperHeightPx = 320,
        themeIndex = theme,
        markType = 0,
        glyphHeightPx = fontSize,
        strokeWidthPx = 2,
        nowMs = nowMs,
    )

    private fun horizontal(result: HorizontalPaginationPlan.PlanResult)
        : HorizontalPaginationPlan.PlanResult.Horizontal {
        assertTrue(result is HorizontalPaginationPlan.PlanResult.Horizontal)
        return result as HorizontalPaginationPlan.PlanResult.Horizontal
    }

    @Test
    fun `横排单页 正文不足一页只出一页且区间闭合`() {
        val plan = horizontal(HorizontalPaginationPlan.plan(input(paragraphs(18))))
        assertEquals(1, plan.pages.size)
        assertEquals(0, plan.pages[0].startOffset)
        assertEquals(18, plan.pages[0].endOffset)
        assertEquals(2, plan.pages[0].lineCount)
    }

    @Test
    fun `跨页 正文超过一页切两页且相邻页区间相接`() {
        val plan = horizontal(HorizontalPaginationPlan.plan(input(paragraphs(90))))
        assertEquals(2, plan.pages.size)
        assertEquals(0, plan.pages[0].startOffset)
        assertEquals(plan.pages[1].startOffset, plan.pages[0].endOffset)
        assertEquals(90, plan.pages[1].endOffset)
        assertEquals(8, plan.pages[0].lineCount)
        assertEquals(2, plan.pages[1].lineCount)
    }

    @Test
    fun `极短章 二十二字仍判横排并收成单页`() {
        val plan = horizontal(HorizontalPaginationPlan.plan(input(paragraphs(24))))
        assertEquals(1, plan.pages.size)
        assertEquals(24, plan.pages[0].endOffset)
        assertTrue(plan.decisionReason.isNotBlank())
    }

    @Test
    fun `极长章 三百字按每页八行装箱且末页区间覆盖全文`() {
        val plan = horizontal(HorizontalPaginationPlan.plan(input(paragraphs(300))))
        assertEquals(5, plan.pages.size)
        assertEquals(0, plan.pages.first().startOffset)
        assertEquals(300, plan.pages.last().endOffset)
        for (i in 1 until plan.pages.size) {
            assertEquals(plan.pages[i - 1].endOffset, plan.pages[i].startOffset)
        }
    }

    @Test
    fun `空章 无有效段落落显式空章态不出页表`() {
        val result = HorizontalPaginationPlan.plan(input(emptyList()))
        assertTrue(result is HorizontalPaginationPlan.PlanResult.EmptyChapter)
        assertTrue((result as HorizontalPaginationPlan.PlanResult.EmptyChapter).reason.isNotBlank())
    }

    @Test
    fun `主题切换 同一正文换主题序号页表不变而墨色阶与高对比开关跟随`() {
        const val body = 18
        val light = horizontal(HorizontalPaginationPlan.plan(input(paragraphs(body), theme = 0, width = 360)))
        val night = horizontal(HorizontalPaginationPlan.plan(input(paragraphs(body), theme = 3, width = 360)))

        assertEquals(light.pages.size, night.pages.size)
        assertEquals(light.pages[0].endOffset, night.pages[0].endOffset)

        val lightTheme = light.theme as ThemeResult.Ready
        val nightTheme = night.theme as ThemeResult.Ready
        assertEquals(840, lightTheme.bodyLevel)
        assertFalse(lightTheme.highContrast)
        assertEquals(170, nightTheme.bodyLevel)
        assertTrue(nightTheme.highContrast)
    }

    @Test
    fun `非横排待定 段落均长不足下限交回待定决策不出横排页表`() {
        val result = HorizontalPaginationPlan.plan(input(paragraphs(5)))
        assertTrue(result is HorizontalPaginationPlan.PlanResult.NonHorizontal)
        assertTrue((result as HorizontalPaginationPlan.PlanResult.NonHorizontal).decision.reason.isNotBlank())
    }

    @Test
    fun `预设缺字号 宿主落 Empty 编排仍按最小容量兜底出页且带回快照`() {
        val plan = horizontal(
            HorizontalPaginationPlan.plan(input(paragraphs(18), fontSize = 0)),
        )
        assertTrue(plan.pages.isNotEmpty())
        assertTrue(plan.preset is io.legado.app.core.host.hpreset.PresetResult.Empty)
    }
}
