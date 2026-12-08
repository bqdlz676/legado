package io.legado.app.core.host.gildfinishstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 髹金分阶主机测试：覆盖五阶正常落阶、四档边界归属、非法入参与幂等。
 * 边界口径：恰等于边界值归入高阶工序。
 */
class GildfinishStepHostTest {

    private val host = GildfinishStepHost()

    @Test
    fun `最薄厚度归入刮灰阶`() {
        val m = host.classify(0.05)
        assertEquals(1, m.stageIndex)
        assertEquals(GildfinishStepSpec.STAGE_1, m.stageName)
    }

    @Test
    fun `第一档边界值归入披麻高阶`() {
        val m = host.classify(GildfinishStepSpec.BOUNDARY_1)
        assertEquals(2, m.stageIndex)
        assertTrue(m.isBoundaryHit)
    }

    @Test
    fun `第二档边界值归入打底高阶`() {
        val m = host.classify(GildfinishStepSpec.BOUNDARY_2)
        assertEquals(3, m.stageIndex)
    }

    @Test
    fun `第三档边界值归入贴金高阶`() {
        val m = host.classify(GildfinishStepSpec.BOUNDARY_3)
        assertEquals(4, m.stageIndex)
    }

    @Test
    fun `第四档边界值归入罩油高阶`() {
        val m = host.classify(GildfinishStepSpec.BOUNDARY_4)
        assertEquals(5, m.stageIndex)
    }

    @Test
    fun `中间厚度落入对应阶`() {
        val m = host.classify(0.45)
        assertEquals(2, m.stageIndex)
    }

    @Test
    fun `负厚度返回负向错误码不抛异常`() {
        val m = host.classify(-0.2)
        assertEquals(GildfinishStepSpec.CODE_NEGATIVE, m.errorCode)
    }

    @Test
    fun `NaN 厚度返回非有限错误码`() {
        val m = host.classify(Double.NaN)
        assertEquals(GildfinishStepSpec.CODE_NON_FINITE, m.errorCode)
    }

    @Test
    fun `无穷厚度返回非有限错误码`() {
        val m = host.classify(Double.POSITIVE_INFINITY)
        assertEquals(GildfinishStepSpec.CODE_NON_FINITE, m.errorCode)
    }

    @Test
    fun `极大有限厚度归入罩油阶`() {
        val m = host.classify(50.0)
        assertEquals(5, m.stageIndex)
    }

    @Test
    fun `边界值识别为边界命中`() {
        assertTrue(host.isBoundaryValue(GildfinishStepSpec.BOUNDARY_2))
        assertFalse(host.isBoundaryValue(0.42))
    }

    @Test
    fun `同一厚度两次判定等值幂等`() {
        val first = host.classify(0.75)
        val second = host.classify(0.75)
        assertEquals(first, second)
    }

    @Test
    fun `五阶工序名均可由序号取回`() {
        assertEquals(GildfinishStepSpec.STAGE_1, host.stageNameOf(1))
        assertEquals(GildfinishStepSpec.STAGE_3, host.stageNameOf(3))
        assertEquals(GildfinishStepSpec.STAGE_5, host.stageNameOf(5))
    }

    @Test
    fun `落阶序号落在一到五之间`() {
        val m = host.classify(0.9)
        assertTrue(m.stageIndex in 1..5)
    }

    @Test
    fun `落阶厚度满足下界含上界不含口径`() {
        val m = host.classify(0.60)
        assertTrue(m.thickness >= m.lowerBound)
        assertTrue(m.thickness < m.upperBound)
    }

    @Test
    fun `批量分类空列表返回空表`() {
        assertTrue(host.batchClassify(emptyList()).isEmpty())
    }

    @Test
    fun `批量分类各阶计数与快照一致`() {
        val rows = host.batchClassify(listOf(0.05, 0.30, 0.60, 0.90, 1.20))
        val snap = GildfinishStepStats().summarize(rows)
        assertEquals(5, snap.classifiedCount)
        assertEquals(1, snap.stageCounts[0])
        assertEquals(1, snap.stageCounts[1])
        assertEquals(1, snap.stageCounts[2])
        assertEquals(1, snap.stageCounts[3])
        assertEquals(1, snap.stageCounts[4])
    }

    @Test
    fun `层级达标余量与末阶判定回查`() {
        val first = host.classify(0.05)
        assertFalse(host.meetsStage(0.05, 2))
        assertTrue(host.belowStage(0.05, 2))
        assertEquals(2, host.nextStageOf(first))
        assertEquals(0.25, host.gapToNext(first), 1e-9)

        val top = host.classify(50.0)
        assertTrue(host.isTopStage(top))
        assertEquals(5, host.nextStageOf(top))
        assertEquals(0.0, host.gapToNext(top), 1e-9)
    }

    @Test
    fun `汇总混合批次占比均值极差与非法清单回查`() {
        val rows = host.batchClassify(listOf(0.05, 0.30, 1.20, -0.2))
        val stats = GildfinishStepStats()
        val snap = stats.summarize(rows)
        assertEquals(4, snap.total)
        assertEquals(3, snap.classifiedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(2, snap.boundaryHitCount)
        assertEquals(1, stats.countByStage(rows, 1))
        assertEquals(1, stats.topStageCount(rows))
        assertEquals(0.25, stats.ratioByStage(rows, 5), 1e-9)
        assertEquals(1.20, stats.avgThicknessByStage(rows, 5), 1e-9)
        assertEquals(0.75, stats.boundaryAverage(rows), 1e-9)
        assertEquals(1.15, stats.thicknessSpan(rows), 1e-9)
        assertEquals(0.75, stats.qualifiedRatio(rows), 1e-9)
        assertEquals(1, stats.invalidList(rows).size)
        assertTrue(stats.coveredStageNames(rows).contains(GildfinishStepSpec.STAGE_5))
    }
}
