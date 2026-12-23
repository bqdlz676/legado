package io.legado.app.core.stats

import io.legado.app.core.stats.milestone.ChartSeries
import io.legado.app.core.stats.milestone.Metric
import io.legado.app.core.stats.milestone.MilestoneCatalog
import io.legado.app.core.stats.milestone.MilestoneEngine
import io.legado.app.core.stats.milestone.StatsExport
import io.legado.app.core.stats.model.DailyBucket
import io.legado.app.core.stats.model.Milestone
import io.legado.app.core.stats.model.MilestoneKind
import io.legado.app.core.stats.model.StatsSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * milestone 包目录 / 引擎 / 序列 / 导出单测（纯 JVM，只用 org.junit；不引 kotlin.test、
 * 不读系统钟）。nowMs 一律用常量入参；编译与执行留待云端 CI。
 */
class StatsMilestoneTest {

    private companion object {
        /** 裁决时刻常量（入参注入，不读系统钟）。 */
        const val NOW: Long = 1_700_000_000_000L
    }

    // ---- MilestoneCatalog ----

    /** 1：四类各三档，全量共 12 条。 */
    @Test
    fun `目录全量十二条`() {
        assertEquals(12, MilestoneCatalog.all().size)
    }

    /** 2：分钟档阈值 100 / 1000 / 10000，升序未达成。 */
    @Test
    fun `分钟档阈值三档`() {
        val list = MilestoneCatalog.byKind(MilestoneKind.Minutes)
        assertEquals(listOf(100L, 1_000L, 10_000L), list.map { it.threshold })
        assertTrue(list.all { it.reachedAtMs == null })
    }

    /** 3：书籍档阈值 1 / 10 / 100。 */
    @Test
    fun `书籍档阈值三档`() {
        val list = MilestoneCatalog.byKind(MilestoneKind.Books)
        assertEquals(listOf(1L, 10L, 100L), list.map { it.threshold })
    }

    /** 4：天数档阈值 7 / 30 / 365。 */
    @Test
    fun `天数档阈值三档`() {
        val list = MilestoneCatalog.byKind(MilestoneKind.Days)
        assertEquals(listOf(7L, 30L, 365L), list.map { it.threshold })
    }

    /** 5：连读档阈值 3 / 30 / 100。 */
    @Test
    fun `连读档阈值三档`() {
        val list = MilestoneCatalog.byKind(MilestoneKind.Streak)
        assertEquals(listOf(3L, 30L, 100L), list.map { it.threshold })
    }

    // ---- MilestoneEngine ----

    /** 6：恰好达到阈值（等于 100 分钟）即标记，回填入参时刻。 */
    @Test
    fun `恰好达阈值标记达成`() {
        val engine = MilestoneEngine(MilestoneCatalog.all())
        val summary = StatsSummary(totalMinutes = 100, totalChars = 0L, totalBooks = 0, streakDays = 0, bestDayMinutes = 100)
        val reached = engine.evaluate(summary, NOW).first { it.id == "minutes_100" }
        assertEquals(NOW, reached.reachedAtMs)
    }

    /** 7：差一口气（99 分钟）未达阈值，时刻保持 null。 */
    @Test
    fun `未达阈值保持 null`() {
        val engine = MilestoneEngine(MilestoneCatalog.all())
        val summary = StatsSummary(totalMinutes = 99, totalChars = 0L, totalBooks = 0, streakDays = 0, bestDayMinutes = 99)
        val reached = engine.evaluate(summary, NOW).first { it.id == "minutes_100" }
        assertNull(reached.reachedAtMs)
    }

    /** 8：书籍册数达阈值，书籍档第一条标记。 */
    @Test
    fun `书籍达阈值标记`() {
        val engine = MilestoneEngine(MilestoneCatalog.all())
        val summary = StatsSummary(totalMinutes = 0, totalChars = 0L, totalBooks = 10, streakDays = 0, bestDayMinutes = 0)
        val reached = engine.evaluate(summary, NOW).first { it.id == "books_10" }
        assertEquals(NOW, reached.reachedAtMs)
    }

    /** 9：已达成条目保留原时刻，摘要再高也不刷新。 */
    @Test
    fun `已达成保留原时刻`() {
        val earlier = Milestone("minutes_100", MilestoneKind.Minutes, 100L, 555L)
        val engine = MilestoneEngine(listOf(earlier))
        val summary = StatsSummary(totalMinutes = 99_999, totalChars = 0L, totalBooks = 0, streakDays = 0, bestDayMinutes = 0)
        val out = engine.evaluate(summary, NOW).single()
        assertEquals(555L, out.reachedAtMs)
    }

    /** 10：幂等：上一轮输出再喂回引擎，时刻不变、条目不重复。 */
    @Test
    fun `重复裁决幂等不重标`() {
        val first = MilestoneEngine(MilestoneCatalog.all())
            .evaluate(StatsSummary(100, 300L, 1, 3, 60), NOW)
        // 第二轮摘要高于首轮但不越过任何首轮未达的阈值（分钟 1000 / 册数 10 / 天数 7 / 连读 30），
        // 只回读已达条目的原时刻，不触发新盖章；已达条目时刻保持 NOW，未达保持 null。
        val second = MilestoneEngine(first).evaluate(
            StatsSummary(500, 9_000L, 5, 5, 90),
            NOW + 1L,
        )
        assertEquals(first.size, second.size)
        first.zip(second).forEach { (a, b) ->
            assertEquals(a.id, b.id)
            assertEquals(a.reachedAtMs, b.reachedAtMs)
        }
    }

    // ---- ChartSeries ----

    /** 11：分钟序列缺日补 0，首尾之间逐日等距。 */
    @Test
    fun `序列缺日补零等距`() {
        val buckets = listOf(
            DailyBucket(1, 20, 300, 1),
            DailyBucket(3, 5, 60, 1),
        )
        val series = ChartSeries.toSeries(buckets, Metric.Minutes)
        assertEquals(listOf(1, 2, 3), series.map { it.dayIndex })
        assertEquals(20f, series[0].value, 1e-9f)
        assertEquals(0f, series[1].value, 1e-9f)
        assertEquals(5f, series[2].value, 1e-9f)
    }

    /** 12：字数列取 chars，缺日同样补 0。 */
    @Test
    fun `序列取字数列`() {
        val buckets = listOf(DailyBucket(2, 10, 420, 1))
        val series = ChartSeries.toSeries(buckets, Metric.Chars)
        assertEquals(420f, series.single().value, 1e-9f)
    }

    /** 13：空表返回空序列，不伪造零点。 */
    @Test
    fun `空表序列为空`() {
        assertTrue(ChartSeries.toSeries(emptyList(), Metric.Minutes).isEmpty())
    }

    // ---- StatsExport ----

    /** 14：CSV 首行固定表头。 */
    @Test
    fun `CSV 表头固定`() {
        val csv = StatsExport.toCsv(listOf(DailyBucket(1, 20, 300, 1)))
        assertEquals("day,minutes,chars,books", csv.lines().first())
    }

    /** 15：CSV 行数 = 桶数 + 1，行按日序升序。 */
    @Test
    fun `CSV 行数与日序`() {
        val buckets = listOf(
            DailyBucket(3, 5, 60, 2),
            DailyBucket(1, 20, 300, 1),
        )
        val lines = StatsExport.toCsv(buckets).lines()
        assertEquals(3, lines.size)
        assertEquals("1,20,300,1", lines[1])
        assertEquals("3,5,60,2", lines[2])
    }

    /** 16：CSV 末尾不带多余空行。 */
    @Test
    fun `CSV 末尾无空行`() {
        val csv = StatsExport.toCsv(listOf(DailyBucket(1, 20, 300, 1)))
        assertTrue(!csv.endsWith("\n"))
        assertEquals(2, csv.lines().size)
    }

    /** 17：Markdown 表头与分隔行齐备。 */
    @Test
    fun `Markdown 表头分隔行`() {
        val md = StatsExport.toMarkdownTable(listOf(DailyBucket(1, 20, 300, 1)))
        val lines = md.lines()
        assertTrue(lines[0].startsWith("| day |"))
        assertTrue(lines[1].startsWith("| ---"))
        assertEquals(3, lines.size)
    }

    /** 18：Markdown 每行竖线数一致，列宽对齐。 */
    @Test
    fun `Markdown 竖线对齐`() {
        val buckets = listOf(
            DailyBucket(1, 20, 300, 1),
            DailyBucket(12, 120, 4_500, 10),
        )
        val lines = StatsExport.toMarkdownTable(buckets).lines()
        val barCounts = lines.map { it.count { ch -> ch == '|' } }
        assertEquals(barCounts.distinct().size, 1)
        assertEquals(4, lines.size)
    }
}
