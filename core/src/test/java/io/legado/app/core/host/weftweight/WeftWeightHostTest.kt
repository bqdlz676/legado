package io.legado.app.core.host.weftweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序宿主测试：覆盖正例、TopK 截断、两套方案、贡献分解、空态、非法入参与幂等。
 * 候选 A 高容纬低顺滑，B 低容纬高顺滑，C 居中，便于对照两套方案的名次翻转。
 */
class WeftWeightHostTest {

    private val host = WeftWeightHost()
    private val nowMs = 1_700_000_000_000L

    private fun sample(): List<WeftCandidate> = listOf(
        WeftCandidate("A", 10.0, 5.0),
        WeftCandidate("B", 5.0, 10.0),
        WeftCandidate("C", 8.0, 8.0)
    )

    private fun balancedResult(): WeftWeightResult =
        (host.rank(sample(), WeightScheme.BALANCED, 3, nowMs) as WeftWeightState.Ready).result

    @Test
    fun `正常三候选出 Ready 且全量排名三条`() {
        val state = host.rank(sample(), WeightScheme.BALANCED, 3, nowMs)
        val result = (state as WeftWeightState.Ready).result
        assertEquals(3, result.ranking.size)
        assertEquals(3, result.topK.size)
    }

    @Test
    fun `TopK 为 2 时只截取前两条`() {
        val result = (host.rank(sample(), WeightScheme.BALANCED, 2, nowMs) as WeftWeightState.Ready).result
        assertEquals(2, result.topK.size)
        assertEquals(3, result.ranking.size)
    }

    @Test
    fun `均衡方案两段权重各半`() {
        val result = (host.rank(sample(), WeightScheme.BALANCED, 3, nowMs) as WeftWeightState.Ready).result
        assertEquals(0.5, result.capacityWeight, 1e-9)
        assertEquals(0.5, result.smoothWeight, 1e-9)
    }

    @Test
    fun `顺滑优先方案权重向顺滑倾斜`() {
        val result = (host.rank(sample(), WeightScheme.SMOOTH_FIRST, 3, nowMs) as WeftWeightState.Ready).result
        assertEquals(0.35, result.capacityWeight, 1e-9)
        assertEquals(0.65, result.smoothWeight, 1e-9)
    }

    @Test
    fun `逐条贡献两段占比之和为一`() {
        val result = (host.rank(sample(), WeightScheme.BALANCED, 3, nowMs) as WeftWeightState.Ready).result
        for (item in result.ranking) {
            assertEquals(1.0, item.capacityShare + item.smoothnessShare, 1e-9)
        }
    }

    @Test
    fun `均衡方案下居中的 C 总分最高排第一`() {
        val result = (host.rank(sample(), WeightScheme.BALANCED, 3, nowMs) as WeftWeightState.Ready).result
        assertEquals("C", result.topK.first().id)
    }

    @Test
    fun `顺滑优先方案下高顺滑的 B 排第一`() {
        val result = (host.rank(sample(), WeightScheme.SMOOTH_FIRST, 3, nowMs) as WeftWeightState.Ready).result
        assertEquals("B", result.topK.first().id)
    }

    @Test
    fun `空候选表进入 Empty 态`() {
        val state = host.rank(emptyList(), WeightScheme.BALANCED, 3, nowMs)
        assertTrue(state is WeftWeightState.Empty)
    }

    @Test
    fun `候选含 NaN 返回非有限错误码`() {
        val bad = listOf(WeftCandidate("X", Double.NaN, 5.0))
        val state = host.rank(bad, WeightScheme.BALANCED, 3, nowMs)
        assertEquals(WeightErrorCode.ERR_NAN, (state as WeftWeightState.Failed).code)
    }

    @Test
    fun `负打分返回负值错误码`() {
        val bad = listOf(WeftCandidate("X", -1.0, 5.0))
        val state = host.rank(bad, WeightScheme.BALANCED, 3, nowMs)
        assertEquals(WeightErrorCode.ERR_NEGATIVE, (state as WeftWeightState.Failed).code)
    }

    @Test
    fun `全零打分返回零基准错误码不除零`() {
        val bad = listOf(WeftCandidate("X", 0.0, 0.0))
        val state = host.rank(bad, WeightScheme.BALANCED, 3, nowMs)
        assertEquals(WeightErrorCode.ERR_ZERO_SCALE, (state as WeftWeightState.Failed).code)
    }

    @Test
    fun `K 大于表长钳制到表长`() {
        val result = (host.rank(sample(), WeightScheme.BALANCED, 99, nowMs) as WeftWeightState.Ready).result
        assertEquals(3, result.topK.size)
    }

    @Test
    fun `K 为零降为 Degraded 仍出全量排名`() {
        val state = host.rank(sample(), WeightScheme.BALANCED, 0, nowMs)
        assertTrue(state is WeftWeightState.Degraded)
        val result = (state as WeftWeightState.Degraded).result
        assertEquals(3, result?.ranking?.size)
        assertEquals(0, result?.topK?.size)
    }

    @Test
    fun `K 为负返回非法 K 错误码`() {
        val state = host.rank(sample(), WeightScheme.BALANCED, -1, nowMs)
        assertEquals(WeightErrorCode.ERR_BAD_K, (state as WeftWeightState.Failed).code)
    }

    @Test
    fun `同一入参重复排序幂等一致`() {
        val first = host.rank(sample(), WeightScheme.SMOOTH_FIRST, 2, nowMs)
        val second = host.rank(sample(), WeightScheme.SMOOTH_FIRST, 2, nowMs)
        assertEquals(first, second)
    }

    @Test
    fun `排名名次从一递增`() {
        val result = (host.rank(sample(), WeightScheme.BALANCED, 3, nowMs) as WeftWeightState.Ready).result
        assertEquals(1, result.ranking[0].rank)
        assertEquals(2, result.ranking[1].rank)
        assertEquals(3, result.ranking[2].rank)
    }

    @Test
    fun `统计空态基线全零`() {
        val fresh = WeftWeightHost()
        val stats = fresh.snapshot()
        assertEquals(0, stats.callCount)
        assertEquals(0, stats.rankedCount)
        assertEquals(0, stats.failedCount)
    }

    @Test
    fun `复位后回到 Empty 且计数清空`() {
        host.rank(sample(), WeightScheme.BALANCED, 3, nowMs)
        host.reset(nowMs + 1L)
        assertTrue(host.lastState is WeftWeightState.Empty)
        assertEquals(0, host.snapshot().callCount)
    }

    @Test
    fun `rankIds follow ranking order and candidateCount matches`() {
        val result = balancedResult()
        assertEquals(listOf("C", "A", "B"), host.rankIds(result))
        assertEquals(3, host.candidateCount(sample()))
    }

    @Test
    fun `findById hits known candidate and misses unknown`() {
        val result = balancedResult()
        assertEquals("A", host.findById(result, "A")?.id)
        assertEquals(null, host.findById(result, "Z"))
    }

    @Test
    fun `firstOf returns top ranked and scoreGap compares totals`() {
        val result = balancedResult()
        assertEquals("C", host.firstOf(result)?.id)
        val top = result.ranking.first { it.id == "C" }
        val second = result.ranking.first { it.id == "A" }
        assertEquals(0.05, host.scoreGap(top, second), 1e-9)
    }

    @Test
    fun `averageScore matches mean of totals`() {
        val result = balancedResult()
        assertEquals(2.30 / 3.0, host.averageScore(result), 1e-9)
    }

    @Test
    fun `schemeLabels and weights exposed per scheme`() {
        assertEquals(listOf("均衡", "顺滑优先"), host.schemeLabels())
        assertEquals(0.5 to 0.5, host.weights(WeightScheme.BALANCED))
        assertEquals(0.35 to 0.65, host.weights(WeightScheme.SMOOTH_FIRST))
    }

    @Test
    fun `explain 单条输出两段占比与总分三行`() {
        val result = balancedResult()
        val top = result.ranking.first { it.id == "C" }
        assertEquals(
            listOf("容纬段占比 0.50", "顺滑段占比 0.50", "总分 0.8000"),
            host.explain(top)
        )
    }

    @Test
    fun `describeScheme 写成权重口径一句文案`() {
        assertEquals("均衡：容纬权重 0.50，顺滑权重 0.50", host.describeScheme(WeightScheme.BALANCED))
        assertEquals("顺滑优先：容纬权重 0.35，顺滑权重 0.65", host.describeScheme(WeightScheme.SMOOTH_FIRST))
    }

    @Test
    fun `explainResult 首行方案口径其后逐名次列榜首`() {
        val result = balancedResult()
        val lines = host.explainResult(result)
        assertEquals(host.describeScheme(result.scheme), lines.first())
        assertEquals(4, lines.size)
        assertEquals("第 1 名 C，总分 0.8000", lines[1])
    }

    @Test
    fun `describeFailure 错误码文案回源`() {
        assertEquals("候选表为空，无可排序梭次", WeftWeightMath.describeFailure(WeightErrorCode.ERR_EMPTY))
    }

    @Test
    fun `schemeList 两套方案在册`() {
        assertEquals(2, WeftWeightMath.schemeList().size)
    }
}
