package io.legado.app.core.host.streetblockweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 街区双权重排序 Host 单测：覆盖正常排序、两套权重切换、贡献分解、
 * 归一化边界、空批/全零、非法入参、TopK 裁剪、并列稳定性与幂等。
 */
class StreetblockweightHostTest {

    private val host = StreetblockweightHost

    private val blocks = listOf(
        BlockProfile("A", 10, 1000),
        BlockProfile("B", 50, 200),
        BlockProfile("C", 30, 600)
    )

    @Test
    fun `均权下并列总分按标识升序排名`() {
        val outcome = host.rank(blocks, WeightScheme.EQUAL, 3) as WeightOutcome.Ok
        assertEquals(listOf("A", "B", "C"), outcome.scores.map { it.id })
        assertEquals(1, outcome.scores.first().rank)
    }

    @Test
    fun `均权得分由两段归一化加权合成`() {
        val outcome = host.rank(blocks, WeightScheme.EQUAL, 3) as WeightOutcome.Ok
        val a = outcome.scores.first { it.id == "A" }
        assertEquals(0.6, a.total, 1.0e-9)
    }

    @Test
    fun `摊档优先方案下高摊档街区升至首位`() {
        val outcome = host.rank(blocks, WeightScheme.STALL_FIRST, 3) as WeightOutcome.Ok
        assertEquals("B", outcome.scores.first().id)
        assertEquals(0.76, outcome.scores.first().total, 1.0e-9)
    }

    @Test
    fun `每条结果摊档段与客流段之和等于总分`() {
        val outcome = host.rank(blocks, WeightScheme.EQUAL, 3) as WeightOutcome.Ok
        for (score in outcome.scores) {
            assertEquals(score.total, host.breakdown(score), 1.0e-9)
        }
    }

    @Test
    fun `归一化后批次最大值拿满对应权重段`() {
        val outcome = host.rank(blocks, WeightScheme.EQUAL, 3) as WeightOutcome.Ok
        val maxStalls = outcome.scores.first { it.id == "B" }
        val maxVisitors = outcome.scores.first { it.id == "A" }
        assertEquals(0.5, maxStalls.stallPart, 1.0e-9)
        assertEquals(0.5, maxVisitors.visitorPart, 1.0e-9)
    }

    @Test
    fun `空批次返回成功空榜`() {
        val outcome = host.rank(emptyList(), WeightScheme.EQUAL, 5) as WeightOutcome.Ok
        assertTrue(outcome.scores.isEmpty())
    }

    @Test
    fun `全零批次归一化除零后总分全为零`() {
        val zero = listOf(BlockProfile("X", 0, 0), BlockProfile("Y", 0, 0))
        val outcome = host.rank(zero, WeightScheme.EQUAL, 5) as WeightOutcome.Ok
        assertTrue(outcome.scores.all { it.total == 0.0 })
    }

    @Test
    fun `负摊档数返回负值错误码`() {
        val bad = listOf(BlockProfile("Z", -2, 100))
        val outcome = host.rank(bad, WeightScheme.EQUAL, 5) as WeightOutcome.Fail
        assertEquals(WeightErrorCode.NEGATIVE_METRIC.code, outcome.error.code)
    }

    @Test
    fun `空标识返回标识错误码`() {
        val bad = listOf(BlockProfile("  ", 10, 100))
        val outcome = host.rank(bad, WeightScheme.EQUAL, 5) as WeightOutcome.Fail
        assertEquals(WeightErrorCode.BLANK_ID.code, outcome.error.code)
    }

    @Test
    fun `TopK大于批次长度时返回全部`() {
        val outcome = host.rank(blocks, WeightScheme.EQUAL, 10) as WeightOutcome.Ok
        assertEquals(3, outcome.scores.size)
    }

    @Test
    fun `TopK小于等于零时返回全部`() {
        val outcome = host.rank(blocks, WeightScheme.EQUAL, 0) as WeightOutcome.Ok
        assertEquals(3, outcome.scores.size)
    }

    @Test
    fun `同分时排名顺序稳定可复现`() {
        val first = host.rank(blocks, WeightScheme.EQUAL, 3) as WeightOutcome.Ok
        val second = host.rank(blocks, WeightScheme.EQUAL, 3) as WeightOutcome.Ok
        assertEquals(first.scores.map { it.id }, second.scores.map { it.id })
    }

    @Test
    fun `同一批次同一方案两次排序结果一致即幂等`() {
        assertEquals(
            host.rank(blocks, WeightScheme.STALL_FIRST, 2),
            host.rank(blocks, WeightScheme.STALL_FIRST, 2)
        )
    }

    @Test
    fun `两套方案榜单完全重叠时重叠比例为一`() {
        val equal = host.rank(blocks, WeightScheme.EQUAL, 3)
        val stallFirst = host.rank(blocks, WeightScheme.STALL_FIRST, 3)
        val overlap = StreetblockweightStats.overlap(equal, stallFirst)
        assertEquals(3, overlap.common.size)
        assertEquals(1.0, overlap.ratio, 1.0e-9)
    }

    @Test
    fun `汇总取首位并计算平均分`() {
        val outcome = host.rank(blocks, WeightScheme.STALL_FIRST, 3)
        val summary = StreetblockweightStats.summarize(outcome)
        assertEquals(3, summary.okCount)
        assertEquals("B", summary.topId)
        assertTrue(summary.avgTotal > 0.0)
    }

    // 主路径：TopK 取 1 为合法下限等号，榜单只留首名，名次从 1 起编。
    @Test
    fun topKOneLowerBoundReturnsSingle() {
        val outcome = host.rank(blocks, WeightScheme.EQUAL, 1) as WeightOutcome.Ok
        assertEquals(1, outcome.scores.size)
        assertEquals(1, outcome.scores.first().rank)
    }

    // 边界：客流 0 为非负下限等号合法，不判负指标，正常入排出榜。
    @Test
    fun zeroVisitorsLowerBoundAccepted() {
        val one = listOf(BlockProfile("D", 10, 0))
        val outcome = host.rank(one, WeightScheme.EQUAL, 3) as WeightOutcome.Ok
        assertEquals("D", outcome.scores.first().id)
        assertEquals(1, outcome.scores.size)
    }
}
