package io.legado.app.core.host.noonweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * noonweight 纯 JVM 单测：三套权重排序、TopK 截断、贡献分解、非法入参与幂等。
 */
class NoonweightHostTest {

    private fun host() = NoonweightHost()

    private fun entry(segment: String, minutes: Int, intensity: Double) =
        WeightEntry(segment, minutes, intensity)

    private fun sampleEntries() = listOf(
        entry("A", 300, 0.2),
        entry("B", 120, 0.9),
        entry("C", 60, 0.5),
    )

    /** 时长权重：按分钟数降序 A、B、C。 */
    @Test
    fun `时长权重按分钟排序`() {
        val result = host().rank(sampleEntries(), WeightScheme.DURATION, 3)
        assertTrue(result.isOk)
        assertEquals(listOf("A", "B", "C"), result.items.map { it.segment })
    }

    /** 光强权重：按光强降序 B、C、A。 */
    @Test
    fun `光强权重按亮度排序`() {
        val result = host().rank(sampleEntries(), WeightScheme.INTENSITY, 3)
        assertEquals(listOf("B", "C", "A"), result.items.map { it.segment })
    }

    /** 双权重：乘积 B=108、A=60、C=30，顺序 B、A、C。 */
    @Test
    fun `双权重按乘积排序`() {
        val result = host().rank(sampleEntries(), WeightScheme.DUAL, 3)
        assertEquals(listOf("B", "A", "C"), result.items.map { it.segment })
    }

    /** TopK 截断：取前两名。 */
    @Test
    fun `TopK 截断到指定条数`() {
        val result = host().rank(sampleEntries(), WeightScheme.DUAL, 2)
        assertEquals(2, result.topK.size)
        assertEquals(listOf("B", "A"), result.topK.map { it.segment })
    }

    /** TopK 大于条目数时返回全部，不补空。 */
    @Test
    fun `TopK 过大取全部`() {
        val result = host().rank(sampleEntries(), WeightScheme.DURATION, 50)
        assertEquals(3, result.topK.size)
    }

    /** 贡献百分比之和回到 100。 */
    @Test
    fun `贡献百分比对账`() {
        val result = host().rank(sampleEntries(), WeightScheme.DUAL, 3)
        val sum = result.items.sumOf { it.contributionPct }
        assertEquals(100.0, sum, 1e-6)
    }

    /** 空条目回 EMPTY，列表为空不崩。 */
    @Test
    fun `空条目返回确定空结果`() {
        val result = host().rank(emptyList(), WeightScheme.DUAL, 3)
        assertEquals(WeightCode.EMPTY, result.code)
        assertTrue(result.items.isEmpty())
    }

    /** 负时长判 BAD_MINUTES。 */
    @Test
    fun `负时长判非法`() {
        val bad = listOf(entry("X", -10, 0.5))
        val result = host().rank(bad, WeightScheme.DURATION, 3)
        assertEquals(WeightCode.BAD_MINUTES, result.code)
    }

    /** NaN 光强判 BAD_INTENSITY。 */
    @Test
    fun `NaN 光强判非法`() {
        val bad = listOf(entry("X", 100, Double.NaN))
        val result = host().rank(bad, WeightScheme.INTENSITY, 3)
        assertEquals(WeightCode.BAD_INTENSITY, result.code)
    }

    /** 得分并列时按段名字典序升序兜底。 */
    @Test
    fun `并列按段名升序`() {
        val tied = listOf(entry("Y", 100, 0.5), entry("X", 100, 0.1))
        val result = host().rank(tied, WeightScheme.DURATION, 2)
        assertEquals(listOf("X", "Y"), result.items.map { it.segment })
    }

    /** 重复排序结果一致，保证幂等。 */
    @Test
    fun `重复排序幂等`() {
        val first = host().rank(sampleEntries(), WeightScheme.DUAL, 3)
        val second = host().rank(sampleEntries(), WeightScheme.DUAL, 3)
        assertEquals(first.items.map { it.segment }, second.items.map { it.segment })
        assertEquals(first.totalScore, second.totalScore, 1e-9)
    }

    /** 切换方案：同一批条目顺序随之改变。 */
    @Test
    fun `方案切换改变顺序`() {
        val duration = host().rank(sampleEntries(), WeightScheme.DURATION, 3)
        val intensity = host().rank(sampleEntries(), WeightScheme.INTENSITY, 3)
        assertTrue(duration.items.map { it.segment } != intensity.items.map { it.segment })
    }

    /** 统计榜首贡献占比可读出。 */
    @Test
    fun `统计榜首占比`() {
        val result = host().rank(sampleEntries(), WeightScheme.DUAL, 3)
        val stats = NoonweightStats().summarize(result)
        assertEquals("B", host().topSegment(result))
        assertTrue(stats.top1SharePct > 0.0)
        assertTrue(stats.balanced)
    }

    /** 光强为 0：双权重得分记 0，不产生 NaN。 */
    @Test
    fun `零光强双权重得零分`() {
        val zero = listOf(entry("Z", 120, 0.0), entry("W", 60, 0.8))
        val result = host().rank(zero, WeightScheme.DUAL, 2)
        val z = result.items.first { it.segment == "Z" }
        assertEquals(0.0, z.score, 1e-9)
    }

    /** 时长为 0：时长权重得分记 0。 */
    @Test
    fun `零分钟时长权重得零分`() {
        val zero = listOf(entry("Z", 0, 0.8), entry("W", 60, 0.8))
        val result = host().rank(zero, WeightScheme.DURATION, 2)
        val z = result.items.first { it.segment == "Z" }
        assertEquals(0.0, z.score, 1e-9)
    }

    @Test
    fun `non positive topK rejected`() {
        val result = host().rank(sampleEntries(), WeightScheme.DUAL, 0)
        assertEquals(WeightCode.BAD_TOPK, result.code)
    }

    @Test
    fun `negative intensity rejected`() {
        val bad = listOf(entry("X", 100, -0.3))
        val result = host().rank(bad, WeightScheme.INTENSITY, 3)
        assertEquals(WeightCode.BAD_INTENSITY, result.code)
    }

    @Test
    fun `average score zero and positive counts`() {
        val result = host().rank(sampleEntries(), WeightScheme.DUAL, 3)
        assertEquals(66.0, host().averageScore(result), 1e-9)
        assertEquals(0, host().zeroScoreCount(result))
        assertEquals(3, host().positiveScoreCount(result))
        assertTrue(host().topIsUnique(result))
    }

    @Test
    fun `total minutes and mean intensity`() {
        assertEquals(480, host().totalMinutes(sampleEntries()))
        assertEquals(0.5333333333333333, host().meanIntensity(sampleEntries()), 1e-9)
    }

    @Test
    fun `scheme by name falls back to dual`() {
        assertEquals(WeightScheme.DUAL, WeightScheme.byName("DUAL"))
        assertEquals(WeightScheme.DUAL, WeightScheme.byName("未知方案"))
    }

    @Test
    fun `empty stats snapshot and concentration split`() {
        val stats = NoonweightStats().summarize(WeightResult.invalid(WeightCode.EMPTY, WeightScheme.DUAL, "空态兜底"))
        assertEquals(0, stats.entryCount)
        assertTrue(!NoonweightStats().isBalanced(stats))
        val dual = NoonweightStats().summarize(host().rank(sampleEntries(), WeightScheme.DUAL, 3))
        assertTrue(NoonweightStats().isDiverse(dual))
        assertEquals(100.0, NoonweightStats().restSharePct(dual) + dual.top1SharePct, 1e-6)
    }
}
