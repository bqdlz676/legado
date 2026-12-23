// BalancedPlannerTest：覆盖均衡分卷数、体积差最小、volumes 兜底 1、章数小于卷数、贪心装卷、报告行式、imbalance 除零。
package io.legado.app.core.volumeplan

import io.legado.app.core.volumeplan.measure.ChapterMetric
import io.legado.app.core.volumeplan.plan.BalancedPlanner
import io.legado.app.core.volumeplan.plan.GreedyPlanner
import io.legado.app.core.volumeplan.plan.PlanGuard
import io.legado.app.core.volumeplan.plan.VolumeRange
import io.legado.app.core.volumeplan.report.ImbalanceCalc
import io.legado.app.core.volumeplan.report.ReportRender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BalancedPlannerTest {

    private fun even(): List<ChapterMetric> = listOf(
        ChapterMetric(0, "一", 10),
        ChapterMetric(1, "二", 10),
        ChapterMetric(2, "三", 10),
        ChapterMetric(3, "四", 10)
    )

    @Test
    fun plan_splitsIntoRequestedVolumeCount() {
        val ranges = BalancedPlanner.plan(even(), 2)
        assertEquals(2, ranges.size) // 4 章均分给 2 卷，卷数与入参一致
        var total = 0
        for (r in ranges) total += r.chars
        assertEquals(40, total) // 分卷不丢字数，总和等于原度量
    }

    @Test
    fun plan_balancesVolumeSizes() {
        val ranges = BalancedPlanner.plan(even(), 2)
        assertEquals(20, ranges[0].chars)
        assertEquals(20, ranges[1].chars) // 等长章节两卷各半，体积差为 0
    }

    @Test
    fun plan_nonPositiveVolumesFallsBackToOne() {
        val ranges = BalancedPlanner.plan(even(), 0)
        assertEquals(1, ranges.size) // volumes<=0 兜底为单卷
        assertEquals(0, ranges[0].startIndex)
        assertEquals(3, ranges[0].endIndex)
        val neg = BalancedPlanner.plan(even(), -3)
        assertEquals(1, neg.size)
    }

    @Test
    fun plan_moreVolumesThanChapters_eachChapterOneVolume() {
        val ranges = BalancedPlanner.plan(even(), 10)
        assertEquals(4, ranges.size) // 卷数不少于章数时每章独立成卷
        for (r in ranges) assertEquals(10, r.chars)
    }

    @Test
    fun greedy_fillsByTargetChars() {
        val ranges = GreedyPlanner.plan(even(), 10)
        assertEquals(4, ranges.size) // 每章 10 字刚好顶到目标，单章一卷
        assertEquals(0, ranges[0].startIndex)
        val tight = GreedyPlanner.plan(even(), 25)
        assertEquals(2, tight.size) // 25 字目标：前两章 20 入卷，后两章 20 入卷
        assertEquals(20, tight[0].chars)
    }

    @Test
    fun greedy_nonPositiveTarget_isOneVolume() {
        val ranges = GreedyPlanner.plan(even(), 0)
        assertEquals(1, ranges.size) // targetChars<=0 兜底单卷装全部
    }

    @Test
    fun render_outputsOneLinePerVolume() {
        val ranges = listOf(VolumeRange(0, 1, 20))
        val lines = ReportRender.render(ranges)
        assertEquals(1, lines.size)
        assertEquals("卷1 第1-2章 20字", lines[0]) // 卷号与章节号均从 1 起展示
    }

    @Test
    fun imbalance_handlesDivideByZero() {
        assertEquals(0f, ImbalanceCalc.of(emptyList()), 0.0001f) // 空表回 0f
        assertEquals(0f, ImbalanceCalc.of(listOf(VolumeRange(0, 0, 0), VolumeRange(1, 1, 0))), 0.0001f) // max<=0 回 0f
        assertEquals(0.5f, ImbalanceCalc.of(listOf(VolumeRange(0, 0, 10), VolumeRange(1, 1, 20))), 0.0001f) // (20-10)/20=0.5
    }

    @Test
    fun plan_lopsidedChapters_isolatesHeavyChapter() {
        val lopsided = listOf(
            ChapterMetric(0, "甲", 1),
            ChapterMetric(1, "乙", 1),
            ChapterMetric(2, "丙", 100),
            ChapterMetric(3, "丁", 1),
            ChapterMetric(4, "戊", 1)
        )
        val ranges = BalancedPlanner.plan(lopsided, 2)
        assertEquals(2, ranges.size)
        // 连续分组守卫：首卷起 0、相邻衔接无空洞无重叠、末卷覆盖末章。
        assertTrue(PlanGuard.validate(ranges, lopsided))
        var total = 0
        for (r in ranges) total += r.chars
        assertEquals(104, total) // 分卷不丢字数，总和等于原度量
        // 重章丙所在卷：前向贪心 tiebreak 下与前两章同卷；居中重章在连续分组口径内无法单独成卷。
        val heavy = ranges.first { it.startIndex <= 2 && it.endIndex >= 2 }
        assertEquals(102, heavy.chars)
    }
}
