package io.legado.app.core.host.snapchalkstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 弹线分阶测试：覆盖五档落阶、四道边界等值归属、非法线径、工序顺序复核与汇总空态。
 */
class SnapchalkstepHostTest {

    private val host = SnapchalkstepHost()
    private val stats = SnapchalkstepStats()

    @Test
    fun 细线落入取线阶() {
        val result = host.classify(0.4)
        assertEquals(SnapchalkstepStage.DRAW_LINE, result.stage)
        assertTrue(result.ok)
    }

    @Test
    fun 中细线落入蘸墨阶() {
        val result = host.classify(1.0)
        assertEquals(SnapchalkstepStage.DIP_INK, result.stage)
    }

    @Test
    fun 中线落入定桩阶() {
        val result = host.classify(1.5)
        assertEquals(SnapchalkstepStage.SET_STAKE, result.stage)
    }

    @Test
    fun 中粗线落入弹线阶() {
        val result = host.classify(2.1)
        assertEquals(SnapchalkstepStage.SNAP_LINE, result.stage)
    }

    @Test
    fun 粗线落入校直阶() {
        val result = host.classify(4.0)
        assertEquals(SnapchalkstepStage.STRAIGHTEN, result.stage)
    }

    @Test
    fun 边界零点八归低阶取线() {
        val result = host.classify(SnapchalkstepConst.BOUNDARY_1)
        assertEquals(SnapchalkstepStage.DRAW_LINE, result.stage)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun 边界一点二归低阶蘸墨() {
        val result = host.classify(SnapchalkstepConst.BOUNDARY_2)
        assertEquals(SnapchalkstepStage.DIP_INK, result.stage)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun 边界一点八归低阶定桩() {
        val result = host.classify(SnapchalkstepConst.BOUNDARY_3)
        assertEquals(SnapchalkstepStage.SET_STAKE, result.stage)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun 边界二点五归低阶弹线() {
        val result = host.classify(SnapchalkstepConst.BOUNDARY_4)
        assertEquals(SnapchalkstepStage.SNAP_LINE, result.stage)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun 略高于第一边界进入蘸墨阶() {
        val result = host.classify(0.81)
        assertEquals(SnapchalkstepStage.DIP_INK, result.stage)
        assertFalse(result.boundaryHit)
    }

    @Test
    fun 零线径返回非正错误码() {
        val result = host.classify(0.0)
        assertEquals(SnapchalkstepCode.NON_POSITIVE, result.errorCode)
    }

    @Test
    fun 负线径返回非正错误码() {
        val result = host.classify(-0.5)
        assertEquals(SnapchalkstepCode.NON_POSITIVE, result.errorCode)
    }

    @Test
    fun `NaN 线径返回非有限错误码()`() {
        val result = host.classify(Double.NaN)
        assertEquals(SnapchalkstepCode.NON_FINITE, result.errorCode)
    }

    @Test
    fun 超粗线径返回超上限错误码() {
        val result = host.classify(40.0)
        assertEquals(SnapchalkstepCode.OVER_LIMIT, result.errorCode)
    }

    @Test
    fun 极细线径返回低下限错误码() {
        val result = host.classify(0.01)
        assertEquals(SnapchalkstepCode.UNDER_LIMIT, result.errorCode)
    }

    @Test
    fun 单向递进工序链判为有序() {
        val result = host.checkSequence(listOf(0, 1, 2, 3, 4))
        assertTrue(result.ordered)
        assertEquals(SnapchalkstepCode.OK, result.errorCode)
    }

    @Test
    fun 工序回跳判为无序并给出负跳数() {
        val result = host.checkSequence(listOf(1, 0))
        assertFalse(result.ordered)
        assertEquals(-1, result.gaps[0])
    }

    @Test
    fun 工序原地重复判为无序() {
        val result = host.checkSequence(listOf(2, 2))
        assertFalse(result.ordered)
    }

    @Test
    fun 越界工序下标返回坏下标错误码() {
        val result = host.checkSequence(listOf(0, 9))
        assertEquals(SnapchalkstepCode.BAD_STAGE_INDEX, result.errorCode)
        assertFalse(result.ordered)
    }

    @Test
    fun 空工序链视为有序不抛异常() {
        val result = host.checkSequence(emptyList())
        assertTrue(result.ordered)
        assertTrue(result.gaps.isEmpty())
    }

    @Test
    fun 同一线径重复落阶结果一致() {
        val first = host.classify(1.5)
        val second = host.classify(1.5)
        assertEquals(first.stageIndex, second.stageIndex)
        assertEquals(first.boundaryHit, second.boundaryHit)
    }

    @Test
    fun 空批次汇总返回零值() {
        val batch = stats.summarize(emptyList())
        assertEquals(0, batch.total)
        assertEquals(0.0, stats.diameterSpan(batch), 1e-9)
        assertEquals(0.0, stats.boundaryRatio(batch), 1e-9)
    }

    @Test
    fun 混合批次按工序阶计数() {
        val results = listOf(host.classify(0.4), host.classify(1.0), host.classify(1.0))
        val batch = stats.summarize(results)
        assertEquals(3, batch.validCount)
        assertEquals(1, stats.countOf(batch, SnapchalkstepStage.DRAW_LINE))
        assertEquals(2, stats.countOf(batch, SnapchalkstepStage.DIP_INK))
    }

    @Test
    fun 有序链占比按链条数计算() {
        val ordered = host.checkSequence(listOf(0, 1))
        val broken = host.checkSequence(listOf(1, 0))
        assertEquals(0.5, stats.orderedRatio(listOf(ordered, broken)), 1e-9)
    }
}
