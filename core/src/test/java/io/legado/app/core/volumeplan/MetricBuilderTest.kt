// MetricBuilderTest：覆盖两表对齐、去空白计字、下限剔除（含负兜底）、summary 四项字段。
package io.legado.app.core.volumeplan

import io.legado.app.core.volumeplan.measure.ChapterMetric
import io.legado.app.core.volumeplan.measure.MetricBuilder
import io.legado.app.core.volumeplan.measure.MetricFilter
import io.legado.app.core.volumeplan.measure.MetricSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MetricBuilderTest {

    private fun sample(): List<ChapterMetric> = listOf(
        ChapterMetric(0, "甲", 5),
        ChapterMetric(1, "乙", 0),
        ChapterMetric(2, "丙", 3)
    )

    @Test
    fun build_alignsToShorterSide() {
        val titles = listOf("一", "二", "三")
        val bodies = listOf("正文一", "正文二")
        val result = MetricBuilder.build(titles, bodies)
        assertEquals(2, result.size) // 短表为 2，超长标题被截断对齐
        assertEquals(0, result[0].index)
        assertEquals(1, result[1].index)
        assertEquals("二", result[1].title)
    }

    @Test
    fun build_countsNonWhitespaceChars() {
        val result = MetricBuilder.build(listOf("章"), listOf("  一 二\n三\t"))
        assertEquals(3, result[0].chars) // 去空白后仅剩三个汉字
        val empty = MetricBuilder.build(listOf("章"), listOf("   \n\t "))
        assertEquals(0, empty[0].chars) // 纯空白正文计 0 字
    }

    @Test
    fun dropEmpty_removesBelowLowerBound() {
        val kept = MetricFilter.dropEmpty(sample(), 1)
        assertEquals(2, kept.size) // 0 字章节被剔除，5 与 3 字保留
        assertTrue(kept.all { it.chars >= 1 })
        val kept3 = MetricFilter.dropEmpty(sample(), 3)
        assertEquals(2, kept3.size) // 下限 3：3 字章节满足 >= 保留
        assertTrue(kept3.none { it.chars == 0 })
    }

    @Test
    fun dropEmpty_nonPositiveLimitBecomesOne() {
        val kept = MetricFilter.dropEmpty(sample(), -2)
        assertEquals(2, kept.size) // minChars<=0 兜底为 1，空章仍被剔除
    }

    @Test
    fun summary_holdsFourFields() {
        val summary = MetricSummary(total = 10, max = 8, min = 2, average = 3.33f)
        assertEquals(10, summary.total)
        assertEquals(8, summary.max)
        assertEquals(2, summary.min)
        assertEquals(3.33f, summary.average, 0.01f)
    }
}
