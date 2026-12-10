package io.legado.app.core.host.rudderweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：覆盖两套方案、TopK 截断、贡献分解、非法值兜底、空态与幂等。
 * 样例三船：a 偏推力、b 偏稳度、c 居中；归一化口径见主机注释。
 */
class RudderWeightHostTest {

    private val host = RudderWeightHost()

    private fun sampleBoats(): List<RudderWeightBoat> = listOf(
        RudderWeightBoat("a", 10.0, 5.0),
        RudderWeightBoat("b", 5.0, 10.0),
        RudderWeightBoat("c", 7.0, 7.0)
    )

    @Test
    fun `均衡方案并列时按id升序`() {
        val scores = host.rank(sampleBoats(), RudderWeightScheme.BALANCED, 10)
        assertEquals("a", scores.first().boat.id)
    }

    @Test
    fun `偏稳度船在均衡方案中获得稳度段占比`() {
        val scores = host.rank(sampleBoats(), RudderWeightScheme.BALANCED, 10)
        val b = scores.first { it.boat.id == "b" }
        assertTrue(b.stabilitySegmentShare > b.thrustSegmentShare)
    }

    @Test
    fun `推进优先方案推力船居首`() {
        val scores = host.rank(sampleBoats(), RudderWeightScheme.THRUST_FIRST, 10)
        assertEquals("a", scores.first().boat.id)
    }

    @Test
    fun `TopK按条数截断`() {
        val scores = host.rank(sampleBoats(), RudderWeightScheme.BALANCED, 2)
        assertEquals(2, scores.size)
    }

    @Test
    fun `K大于船数返回全量`() {
        val scores = host.rank(sampleBoats(), RudderWeightScheme.BALANCED, 99)
        assertEquals(3, scores.size)
    }

    @Test
    fun `K为零返回空表`() {
        val scores = host.rank(sampleBoats(), RudderWeightScheme.BALANCED, 0)
        assertTrue(scores.isEmpty())
    }

    @Test
    fun `两段贡献占比之和约为一`() {
        val scores = host.rank(sampleBoats(), RudderWeightScheme.BALANCED, 10)
        scores.forEach {
            assertEquals(1.0, it.thrustSegmentShare + it.stabilitySegmentShare, 1e-9)
        }
    }

    @Test
    fun `NaN入参兜底不抛异常`() {
        val boats = listOf(RudderWeightBoat("x", Double.NaN, Double.NaN))
        val scores = host.rank(boats, RudderWeightScheme.BALANCED, 10)
        assertEquals(1, scores.size)
        assertTrue(scores.first().totalScore >= 0.0)
    }

    @Test
    fun `负值入参按零夹持`() {
        val boats = listOf(RudderWeightBoat("x", -3.0, -4.0))
        val scores = host.rank(boats, RudderWeightScheme.BALANCED, 10)
        // 单船同值 span≤0，按 Host.kt:81-85 中性规则回 0.5（与本文件 :88/:89、:96/:97、:147 口径一致）
        assertEquals(0.5, scores.first().normalizedThrust, 1e-9)
    }

    // 手算：清洗判定 `NaN || <0.0` 才归零，恰为 0.0 属非负保留；单船同值 span≤0，归一回 0.5 中性分。
    @Test
    fun `零值入参保留不归负夹持`() {
        val boats = listOf(RudderWeightBoat("z", 0.0, 0.0))
        val scores = host.rank(boats, RudderWeightScheme.BALANCED, 10)
        assertEquals(1, scores.size)
        assertEquals(0.5, scores.first().normalizedThrust, 1e-9)
        assertEquals(0.5, scores.first().normalizedStability, 1e-9)
    }

    @Test
    fun `单船归一化取中性零点五`() {
        val boats = listOf(RudderWeightBoat("x", 8.0, 8.0))
        val scores = host.rank(boats, RudderWeightScheme.BALANCED, 10)
        assertEquals(0.5, scores.first().normalizedThrust, 1e-9)
        assertEquals(0.5, scores.first().normalizedStability, 1e-9)
    }

    @Test
    fun `空批次返回空表`() {
        assertTrue(host.rank(emptyList(), RudderWeightScheme.BALANCED, 10).isEmpty())
    }

    @Test
    fun `同输入两次排序结果一致幂等`() {
        val first = host.rank(sampleBoats(), RudderWeightScheme.BALANCED, 10)
        val second = host.rank(sampleBoats(), RudderWeightScheme.BALANCED, 10)
        assertEquals(first.map { it.boat.id }, second.map { it.boat.id })
    }

    @Test
    fun `切换方案改变得分`() {
        val balanced = host.rank(sampleBoats(), RudderWeightScheme.BALANCED, 10)
        val thrustFirst = host.rank(sampleBoats(), RudderWeightScheme.THRUST_FIRST, 10)
        val bBalanced = balanced.first { it.boat.id == "b" }
        val bThrust = thrustFirst.first { it.boat.id == "b" }
        assertTrue(bBalanced.totalScore != bThrust.totalScore)
    }

    @Test
    fun `快照榜首id与方案code`() {
        val scores = host.rank(sampleBoats(), RudderWeightScheme.THRUST_FIRST, 10)
        val stats = RudderWeightStats()
        val snapshot = stats.summarize(scores, host)
        assertEquals("a", snapshot.topId)
        assertEquals(RudderWeightScheme.THRUST_FIRST.code, snapshot.schemeCode)
    }

    @Test
    fun `占比均落在零到一区间`() {
        val scores = host.rank(sampleBoats(), RudderWeightScheme.BALANCED, 10)
        scores.forEach {
            assertTrue(it.thrustSegmentShare in 0.0..1.0)
            assertTrue(it.stabilitySegmentShare in 0.0..1.0)
        }
    }

    @Test
    fun `整批同值不产生除零`() {
        val boats = listOf(
            RudderWeightBoat("p", 6.0, 6.0),
            RudderWeightBoat("q", 6.0, 6.0)
        )
        val scores = host.rank(boats, RudderWeightScheme.BALANCED, 10)
        assertEquals(2, scores.size)
        assertTrue(scores.all { it.normalizedThrust == 0.5 })
    }

    @Test
    fun `名次从一起编号`() {
        val scores = host.rank(sampleBoats(), RudderWeightScheme.BALANCED, 10)
        assertEquals(1, scores.first().rank)
    }

    @Test
    fun `高于均分条目数可统计`() {
        val scores = host.rank(sampleBoats(), RudderWeightScheme.BALANCED, 10)
        assertTrue(host.countAboveAverage(scores) in 0..3)
    }
}
