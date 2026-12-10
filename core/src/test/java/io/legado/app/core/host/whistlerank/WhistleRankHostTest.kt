package io.legado.app.core.host.whistlerank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 双权重排序模块测试：排序、TopK、贡献分解、非法剔除、幂等、空态。 */
class WhistleRankHostTest {

    private val host = WhistleRankHost()
    private val stats = WhistleRankStats()

    private fun sampleEntries(): List<RankEntry> {
        return listOf(
            RankEntry("alpha", 6, 0.3),
            RankEntry("bravo", 3, 0.1),
            RankEntry("charlie", 8, 1.2)
        )
    }

    @Test
    fun `均衡方案按总分降序排列`() {
        val result = host.rank(sampleEntries(), WeightScheme.BALANCED, 3)
        val scores = result.rows.map { it.totalScore }
        assertEquals(scores, scores.sortedDescending())
    }

    @Test
    fun `TopK 条数与请求一致`() {
        val result = host.rank(sampleEntries(), WeightScheme.BALANCED, 2)
        assertEquals(2, result.topK.size)
    }

    @Test
    fun `音孔优先方案抬高多孔件名次`() {
        val both = host.rankWithBoth(sampleEntries(), 3)
        val balanced = both.getValue(WeightScheme.BALANCED.name)
        val holeFirst = both.getValue(WeightScheme.HOLE_FIRST.name)
        val charlieBalanced = balanced.rows.indexOfFirst { it.id == "charlie" }
        val charlieHoleFirst = holeFirst.rows.indexOfFirst { it.id == "charlie" }
        assertTrue(charlieHoleFirst <= charlieBalanced)
    }

    @Test
    fun `单行两段占比之和为一`() {
        val result = host.rank(sampleEntries(), WeightScheme.BALANCED, 3)
        for (row in result.rows) {
            assertEquals(1.0, row.holeShare + row.wallShare, 1e-9)
        }
    }

    @Test
    fun `负音孔数件被剔除并记录`() {
        val entries = sampleEntries() + RankEntry("badhole", -2, 0.2)
        val result = host.rank(entries, WeightScheme.BALANCED, 10)
        assertTrue(result.invalidIds.contains("badhole"))
        assertTrue(result.rows.none { it.id == "badhole" })
    }

    @Test
    fun `标准差 NaN 件被剔除`() {
        val entries = sampleEntries() + RankEntry("badstd", 4, Double.NaN)
        val result = host.rank(entries, WeightScheme.BALANCED, 10)
        assertTrue(result.invalidIds.contains("badstd"))
    }

    @Test
    fun `空编号件被剔除`() {
        val entries = sampleEntries() + RankEntry("  ", 4, 0.2)
        val result = host.rank(entries, WeightScheme.BALANCED, 10)
        assertEquals(1, result.invalidIds.size)
    }

    @Test
    fun `空批次返回空结果不抛异常`() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED, 5)
        assertTrue(result.rows.isEmpty())
        assertTrue(result.topK.isEmpty())
        assertTrue(result.invalidIds.isEmpty())
    }

    @Test
    fun `TopK 非正时取空`() {
        val result = host.rank(sampleEntries(), WeightScheme.BALANCED, 0)
        assertTrue(result.topK.isEmpty())
    }

    @Test
    fun `并列时按编号升序兜底`() {
        val entries = listOf(
            RankEntry("zebra", 4, 0.5),
            RankEntry("apple", 4, 0.5)
        )
        val result = host.rank(entries, WeightScheme.BALANCED, 2)
        assertEquals("apple", result.rows.first().id)
    }

    @Test
    fun `同一批次两次排序名次一致（幂等）`() {
        val first = host.rank(sampleEntries(), WeightScheme.HOLE_FIRST, 3)
        val second = host.rank(sampleEntries(), WeightScheme.HOLE_FIRST, 3)
        assertEquals(first.rows.map { it.id }, second.rows.map { it.id })
    }

    @Test
    fun `孔段占比落在零到一之间`() {
        val result = host.rank(sampleEntries(), WeightScheme.BALANCED, 3)
        for (row in result.rows) {
            assertTrue(row.holeShare in 0.0..1.0)
            assertTrue(row.wallShare in 0.0..1.0)
        }
    }

    @Test
    fun `两套方案均可独立运行`() {
        val both = host.rankWithBoth(sampleEntries(), 3)
        assertEquals(2, both.size)
        assertTrue(both.containsKey(WeightScheme.BALANCED.name))
        assertTrue(both.containsKey(WeightScheme.HOLE_FIRST.name))
    }

    @Test
    fun `空批次汇总不除零`() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        val summary = stats.summarize(result)
        assertEquals(0, summary.validCount)
        assertEquals(0.0, summary.avgScore, 1e-9)
    }

    @Test
    fun `两方案榜首分差非负`() {
        val both = host.rankWithBoth(sampleEntries(), 3)
        val gap = stats.topScoreGap(
            both.getValue(WeightScheme.BALANCED.name),
            both.getValue(WeightScheme.HOLE_FIRST.name)
        )
        assertTrue(gap >= 0.0)
    }

    // 主路径：孔数 0、标准差 0.0 压非负下限等号，合法入榜，壁段归一化满分。
    @Test
    fun `zero holes and zero std accepted lower bound`() {
        val entry = RankEntry("zero", 0, 0.0)
        assertTrue(host.isValid(entry))
        val bd = host.breakdown(entry, WeightScheme.BALANCED)
        assertEquals(1.0, bd.wallRaw, 1e-9)
    }

    // 边界：孔数恰为参考上限 8 等号，孔段归一化截断为满分 1.0。
    @Test
    fun `reference holes equal gives full hole raw`() {
        val entry = RankEntry("eight", RankBounds.REFERENCE_HOLES, 0.0)
        val bd = host.breakdown(entry, WeightScheme.BALANCED)
        assertEquals(1.0, bd.holeRaw, 1e-9)
    }
}
