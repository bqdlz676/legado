package io.legado.app.core.host.staffheadstep

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 装柄分阶测试：覆盖五阶落位、四条边界值归低阶、非法入参、幂等与空态汇总。
 * 边界归属是本模块写死的口径，四条边界各有一条专门断言，防止后续改动把归属翻到高阶。
 */
class StaffheadStepHostTest {

    private fun classify(d: Double) = StaffheadStepHost.classify(StaffheadStepInput(d))

    @Test
    fun `细坯 10mm 落选材一阶`() {
        assertEquals(1, classify(10.0).stageIndex)
    }

    @Test
    fun `15mm 落校直二阶`() {
        assertEquals(2, classify(15.0).stageIndex)
    }

    @Test
    fun `20mm 落削杖头三阶`() {
        assertEquals(3, classify(20.0).stageIndex)
    }

    @Test
    fun `28mm 落装柄四阶`() {
        assertEquals(4, classify(28.0).stageIndex)
    }

    @Test
    fun `36mm 落包铜箍五阶`() {
        assertEquals(5, classify(36.0).stageIndex)
    }

    @Test
    fun `边界 12mm 归低阶落选材一阶`() {
        assertEquals(1, classify(12.0).stageIndex)
    }

    @Test
    fun `边界 18mm 归低阶落校直二阶`() {
        assertEquals(2, classify(18.0).stageIndex)
    }

    @Test
    fun `边界 24mm 归低阶落削杖头三阶`() {
        assertEquals(3, classify(24.0).stageIndex)
    }

    @Test
    fun `边界 32mm 归低阶落装柄四阶`() {
        assertEquals(4, classify(32.0).stageIndex)
    }

    @Test
    fun `NaN 杖径返回错误码`() {
        assertEquals(StaffheadStepCodes.ERR_NAN, classify(Double.NaN).code)
    }

    @Test
    fun `负杖径返回错误码`() {
        assertEquals(StaffheadStepCodes.ERR_NON_POSITIVE, classify(-3.0).code)
    }

    @Test
    fun `零杖径返回错误码`() {
        assertEquals(StaffheadStepCodes.ERR_NON_POSITIVE, classify(0.0).code)
    }

    @Test
    fun `极巨杖径返回越界错误码`() {
        assertEquals(StaffheadStepCodes.ERR_OUT_OF_RANGE, classify(90.0).code)
    }

    @Test
    fun `同批次重复落阶结果一致（幂等）`() {
        assertEquals(classify(20.0).stageIndex, classify(20.0).stageIndex)
        assertEquals(classify(32.0).stageName, classify(32.0).stageName)
    }

    @Test
    fun `批次分布计数按阶号对齐`() {
        val results = listOf(classify(10.0), classify(15.0), classify(15.0), classify(36.0))
        val s = StaffheadStepStats.summarize(results)
        assertEquals(4, s.total)
        assertEquals(listOf(1, 2, 0, 0, 1), s.stageCounts)
        assertEquals(2, s.dominantStage)
    }

    @Test
    fun `下一阶阶号顺推末阶回零`() {
        assertEquals(4, StaffheadStepHost.nextStage(3))
        assertEquals(0, StaffheadStepHost.nextStage(5))
    }

    @Test
    fun `上一阶阶号回退步首阶回零`() {
        assertEquals(1, StaffheadStepHost.previousStage(2))
        assertEquals(0, StaffheadStepHost.previousStage(1))
    }

    @Test
    fun `各阶平均杖径按落件均值汇总`() {
        val results = listOf(classify(15.0), classify(17.0), classify(36.0))
        val s = StaffheadStepStats.summarize(results)
        assertEquals(16.0, s.stageAvgMm[1], 1e-9)
        assertEquals(listOf(2, 5), s.occupiedQueue)
    }

    @Test
    fun `空批次汇总为全零确定对象`() {
        val s = StaffheadStepStats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0, s.dominantStage)
        assertEquals(0, s.occupiedStages)
    }

    // 主路径：杖径 1.0 为直径下限等号合法，落选材一阶，错误码 OK。
    @Test
    fun `diameter one lower bound valid`() {
        val result = classify(StaffheadStepLimits.MIN_DIAMETER_MM)
        assertEquals(StaffheadStepCodes.OK, result.code)
        assertEquals(1, result.stageIndex)
    }

    // 边界：杖径 80.0 为直径上限等号合法，落包铜箍五阶，错误码 OK。
    @Test
    fun `diameter eighty upper bound valid`() {
        val result = classify(StaffheadStepLimits.MAX_DIAMETER_MM)
        assertEquals(StaffheadStepCodes.OK, result.code)
        assertEquals(5, result.stageIndex)
    }
}
