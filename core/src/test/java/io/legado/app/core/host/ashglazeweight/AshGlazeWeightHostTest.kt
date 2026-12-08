package io.legado.app.core.host.ashglazeweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

// 权重包测试：两套方案排序、TopK 截断、贡献分解、非法样剔除、幂等、名次连续、方案重合。
// 断言口径：合法样按总分降序；贡献两段占比之和为 1；非法样只计数不进榜。

private val host = AshGlazeWeightHost()
private val stats = AshGlazeWeightStats()

private fun sample(id: String, depth: Double, yield: Double) =
    AshGlazeWeightSample(id, depth, yield)

@Test
fun `均衡方案按总分降序排列`() {
    val samples = listOf(
        sample("A", 80.0, 0.9),
        sample("B", 60.0, 0.4),
        sample("C", 20.0, 0.2)
    )
    val report = host.rankBalanced(samples)
    assertEquals(listOf("A", "B", "C"), report.scores.map { it.sampleId })
}

@Test
fun `呈色优先方案把高深度样排到前面`() {
    val samples = listOf(sample("A", 100.0, 0.0), sample("B", 0.0, 1.0))
    val report = host.rank(samples, WeightScheme.COLOR_FIRST, 2)
    assertEquals("A", report.topK.first().sampleId)
}

@Test
fun `TopK 条数等于给定 K`() {
    val samples = listOf(
        sample("A", 80.0, 0.9),
        sample("B", 60.0, 0.4),
        sample("C", 20.0, 0.2)
    )
    val report = host.rank(samples, WeightScheme.BALANCED, 2)
    assertEquals(2, report.topK.size)
}

@Test
fun `逐条贡献两段占比之和为 1`() {
    val samples = listOf(sample("A", 80.0, 0.9), sample("B", 30.0, 0.3))
    val report = host.rankBalanced(samples)
    for (score in report.scores) {
        assertEquals(1.0, score.colorShare + score.yieldShare, 0.01)
    }
}

@Test
fun `全同分样不触发除零`() {
    val samples = listOf(sample("A", 50.0, 0.5), sample("B", 50.0, 0.5))
    try {
        host.rankBalanced(samples)
    } catch (t: Throwable) {
        fail("批量打分不应抛异常: ${t.message}")
    }
}

@Test
fun `空列表返回空报告不抛异常`() {
    val report = host.rankBalanced(emptyList())
    assertTrue(report.scores.isEmpty())
    assertEquals(0, report.invalidCount)
}

@Test
fun `深度 NaN 样计入非法计数`() {
    val samples = listOf(sample("A", Double.NaN, 0.5), sample("B", 50.0, 0.5))
    val report = host.rankBalanced(samples)
    assertEquals(1, report.invalidCount)
    assertEquals(1, report.scores.size)
}

@Test
fun `负深度样计入非法计数`() {
    val samples = listOf(sample("A", -5.0, 0.5), sample("B", 50.0, 0.5))
    val report = host.rankBalanced(samples)
    assertEquals(1, report.invalidCount)
}

@Test
fun `同一批两次排序结果一致（幂等）`() {
    val samples = listOf(sample("A", 80.0, 0.9), sample("B", 30.0, 0.3))
    val first = host.rankBalanced(samples)
    val second = host.rankBalanced(samples)
    assertEquals(first.scores.map { it.sampleId }, second.scores.map { it.sampleId })
}

@Test
fun `K 超过样数截断到样数`() {
    val samples = listOf(sample("A", 80.0, 0.9), sample("B", 30.0, 0.3))
    val report = host.rank(samples, WeightScheme.BALANCED, 999)
    assertEquals(2, report.topK.size)
}

@Test
fun `K 为 0 返回空 TopK`() {
    val samples = listOf(sample("A", 80.0, 0.9))
    val report = host.rank(samples, WeightScheme.BALANCED, 0)
    assertTrue(report.topK.isEmpty())
}

@Test
fun `名次从 1 起连续编号`() {
    val samples = listOf(sample("A", 80.0, 0.9), sample("B", 60.0, 0.4), sample("C", 20.0, 0.2))
    val report = host.rankBalanced(samples)
    assertEquals(listOf(1, 2, 3), report.scores.map { it.rank })
}

@Test
fun `报告内分数按降序排列`() {
    val samples = listOf(sample("A", 20.0, 0.2), sample("B", 80.0, 0.9), sample("C", 60.0, 0.4))
    val report = host.rankBalanced(samples)
    for (i in 1 until report.scores.size) {
        assertTrue(report.scores[i - 1].totalScore >= report.scores[i].totalScore)
    }
}

@Test
fun `混合非法样批量打分不抛异常`() {
    val samples = listOf(
        sample("A", Double.NaN, 0.5),
        sample("B", -1.0, 0.5),
        sample("C", 120.0, 1.5),
        sample("D", 50.0, 0.5)
    )
    try {
        host.rankBalanced(samples)
    } catch (t: Throwable) {
        fail("批量打分不应抛异常: ${t.message}")
    }
}

@Test
fun `两套方案 TopK 重合数可统计`() {
    val samples = listOf(
        sample("A", 80.0, 0.9),
        sample("B", 60.0, 0.4),
        sample("C", 20.0, 0.2)
    )
    val balanced = host.rank(samples, WeightScheme.BALANCED, 2)
    val colorFirst = host.rank(samples, WeightScheme.COLOR_FIRST, 2)
    assertTrue(stats.topKOverlap(balanced, colorFirst) >= 1)
}

@Test
fun `空批聚合分数离散度为零`() {
    val report = host.rankBalanced(emptyList())
    val summary = stats.summarize(report)
    assertEquals(0.0, summary.scoreSpread, 0.001)
}
