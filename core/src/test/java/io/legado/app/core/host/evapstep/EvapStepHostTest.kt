package io.legado.app.core.host.evapstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 结晶阶段测试：覆盖五阶落阶、四档边界归属、非法入参、幂等与分布口径。
 * 边界用例逐一核对“归高阶”约定，防止后续改公式时把归属翻过来。
 */
class EvapStepHostTest {

    private val host = EvapStepHost()

    @Test
    fun `低浓度归初卤`() {
        val r = host.classify("p1", 80.0)
        assertEquals(CrystallStage.INITIAL, r.stage)
        assertEquals(STEP_OK, r.errorCode)
    }

    @Test
    fun `浮晶区间落浮晶`() {
        val r = host.classify("p2", 160.0)
        assertEquals(CrystallStage.FLOAT, r.stage)
    }

    @Test
    fun `半晶区间落半晶`() {
        val r = host.classify("p3", 240.0)
        assertEquals(CrystallStage.HALF, r.stage)
    }

    @Test
    fun `满晶区间落满晶`() {
        val r = host.classify("p4", 300.0)
        assertEquals(CrystallStage.FULL, r.stage)
    }

    @Test
    fun `高浓度归起盐`() {
        val r = host.classify("p5", 350.0)
        assertEquals(CrystallStage.SALTING, r.stage)
    }

    @Test
    fun `恰在 C1 边界归高阶浮晶`() {
        val r = host.classify("p6", BOUNDARY_C1)
        assertEquals(CrystallStage.FLOAT, r.stage)
        assertTrue(r.onBoundary)
    }

    @Test
    fun `恰在 C2 边界归半晶`() {
        val r = host.classify("p7", BOUNDARY_C2)
        assertEquals(CrystallStage.HALF, r.stage)
        assertTrue(r.onBoundary)
    }

    @Test
    fun `恰在 C3 边界归满晶`() {
        val r = host.classify("p8", BOUNDARY_C3)
        assertEquals(CrystallStage.FULL, r.stage)
        assertTrue(r.onBoundary)
    }

    @Test
    fun `恰在 C4 边界归起盐`() {
        val r = host.classify("p9", BOUNDARY_C4)
        assertEquals(CrystallStage.SALTING, r.stage)
        assertTrue(r.onBoundary)
    }

    @Test
    fun `NaN 浓度返回数值错误码`() {
        val r = host.classify("p10", Double.NaN)
        assertEquals(STEP_NUMERIC, r.errorCode)
    }

    @Test
    fun `负浓度返回负数错误码`() {
        val r = host.classify("p11", -5.0)
        assertEquals(STEP_NEGATIVE, r.errorCode)
    }

    @Test
    fun `非边界样本踩线标记为假`() {
        val r = host.classify("p12", 160.0)
        assertFalse(r.onBoundary)
    }

    @Test
    fun `分布统计各阶计数正确`() {
        val stats = EvapStepStats()
        val rows = stats.distribution(
            listOf(
                StepSample("a", 80.0),
                StepSample("b", 160.0),
                StepSample("c", 160.0),
                StepSample("d", 350.0)
            )
        )
        assertEquals(1, rows.first { it.stage == CrystallStage.INITIAL }.count)
        assertEquals(2, rows.first { it.stage == CrystallStage.FLOAT }.count)
        assertEquals(1, rows.first { it.stage == CrystallStage.SALTING }.count)
    }

    @Test
    fun `幂等同浓度两次落阶一致`() {
        val a = host.classify("x", 240.0)
        val b = host.classify("x", 240.0)
        assertEquals(a.stage, b.stage)
        assertEquals(a.onBoundary, b.onBoundary)
    }

    @Test
    fun `五阶区间首尾衔接不重叠`() {
        val stages = CrystallStage.values()
        for (i in 0 until stages.size - 1) {
            assertEquals(stages[i].high, stages[i + 1].low, 1e-9)
        }
    }

    @Test
    fun `下一阶建议按序号推进`() {
        assertEquals(CrystallStage.FLOAT, host.nextStage(CrystallStage.INITIAL))
        assertEquals(CrystallStage.SALTING, host.nextStage(CrystallStage.FULL))
    }

    @Test
    fun `非法样本不计入分布`() {
        val stats = EvapStepStats()
        val rows = stats.distribution(
            listOf(
                StepSample("a", 160.0),
                StepSample("b", Double.NaN),
                StepSample("c", -1.0)
            )
        )
        assertEquals(1, rows.sumOf { it.count })
        assertEquals(2, stats.invalidCount(listOf(StepSample("b", Double.NaN), StepSample("c", -1.0))))
    }

    @Test
    fun `边界差值趋势注记与反查阶段`() {
        assertEquals(40.0, host.gapToNextBoundary(80.0), 1e-9)
        assertEquals(40.0, host.gapToNextBoundary(160.0), 1e-9)
        assertEquals(20.0, host.gapToNextBoundary(300.0), 1e-9)
        assertEquals(0.0, host.gapToNextBoundary(350.0), 1e-9)
        assertEquals(0.0, host.gapToNextBoundary(Double.NaN), 1e-9)
        assertEquals(Trend.RISING, host.trend(100.0, 130.0))
        assertEquals(Trend.FALLING, host.trend(130.0, 100.0))
        assertEquals(Trend.STABLE, host.trend(100.0, 103.0))
        assertEquals(Trend.UNKNOWN, host.trend(Double.NaN, 103.0))
        assertEquals("落阶完成", host.messageOf(STEP_OK))
        assertEquals("浓度为负", host.messageOf(STEP_NEGATIVE))
        assertEquals("不可测", host.densityLabel(Double.NaN))
        assertEquals("偏淡", host.densityLabel(80.0))
        assertEquals("适中", host.densityLabel(240.0))
        assertEquals("偏咸", host.densityLabel(350.0))
        assertEquals(CrystallStage.INITIAL, host.stageByCode(0))
        assertEquals(CrystallStage.INITIAL, host.stageByCode(99))
    }

    @Test
    fun `行动建议起盐收池阶数与批次上行判定`() {
        assertEquals("收池晒底", host.adviceFor(CrystallStage.SALTING).nextLabel)
        // nextLabel 为下一阶标签字符串（INITIAL→FLOAT，label「浮晶」）（EvapStepHost:101-104）
        assertEquals("浮晶", host.adviceFor(CrystallStage.INITIAL).nextLabel)
        val okInit = host.classify("x", 80.0)
        assertEquals(4, host.stagesToSalting(okInit))
        val okSalt = host.classify("y", 350.0)
        assertEquals(0, host.stagesToSalting(okSalt))
        val bad = host.classify("z", Double.NaN)
        assertEquals(4, host.stagesToSalting(bad))
        assertTrue(host.isBatchRising(mapOf(Trend.RISING to 2, Trend.FALLING to 1)))
        assertFalse(host.isBatchRising(mapOf(Trend.RISING to 1, Trend.FALLING to 2)))
    }

    @Test
    fun `批次统计跨度集中阶起盐池数与均值差`() {
        val stats = EvapStepStats()
        val samples = listOf(
            StepSample("a", 80.0),
            StepSample("b", 160.0),
            StepSample("c", 160.0),
            StepSample("d", 350.0),
            StepSample("e", Double.NaN),
            StepSample("f", -1.0)
        )
        assertEquals(3, stats.coveredStageCount(samples))
        // 第 3/4 轮 was 为旧主件行为，当前实现已修正：两批 160 落 FLOAT，集中阶为 FLOAT（EvapStepStats:56-60）
        assertEquals(CrystallStage.FLOAT, stats.dominantStage(samples))
        assertEquals(1, stats.saltingPoolCount(samples))
        assertEquals(1, stats.maturePoolCount(samples))
        assertEquals(Pair(80.0, 350.0), stats.concentrationSpan(samples))
        assertEquals(30.0, stats.avgGapToNext(samples), 1e-9)
        assertEquals(listOf("e", "f"), stats.invalidSampleIds(samples))
        assertEquals(5, stats.actionBoard().size)
        assertEquals(listOf(120.0, 200.0, 280.0, 320.0), host.boundaries())
        assertEquals(160.0, requireNotNull(stats.avgConcentrationByStage(samples)[CrystallStage.FLOAT]) { "FLOAT 阶段均值应存在" }, 1e-9)
    }
}
