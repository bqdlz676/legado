package io.legado.app.core.host.needlemagnetstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NeedleMagnetStepHost 单元测试：五阶落阶、四档边界归属、边界命中标记、
 * 符号保留、非法入参、幂等、下一阶提示与统计分布。JUnit4。
 */
class NeedleMagnetStepHostTest {

    private val host = NeedleMagnetStepHost()

    /** 零偏角：归入终校阶校偏。 */
    @Test
    fun zeroErrorFallsToCalibrate() {
        val result = host.classify(0.0)
        assertTrue(result.ok)
        assertEquals(NeedleMagnetStepStage.CALIBRATE, result.stage)
    }

    /** 边界归属：恰为 0.5 度归精阶校偏，且记边界命中。 */
    @Test
    fun boundaryHalfDegreeBelongsToCalibrate() {
        val result = host.classify(0.5)
        assertTrue(result.ok)
        assertEquals(NeedleMagnetStepStage.CALIBRATE, result.stage)
        assertTrue(result.boundaryHit)
    }

    /** 越界一点：0.5 度之上入封盘阶。 */
    @Test
    fun aboveHalfDegreeFallsToSeal() {
        val result = host.classify(0.500000001)
        assertEquals(NeedleMagnetStepStage.SEAL, result.stage)
        // 0.500000001 与边界 0.5 的差在 BOUNDARY_EPS(1e-9) 容差内（NeedleMagnetStepHost.kt L61-69），主件记 boundaryHit=true。
        assertTrue(result.boundaryHit)
    }

    /** 边界归属：恰为 2.0 度归封盘阶。 */
    @Test
    fun boundaryTwoDegreesBelongsToSeal() {
        val result = host.classify(2.0)
        assertEquals(NeedleMagnetStepStage.SEAL, result.stage)
        assertTrue(result.boundaryHit)
    }

    /** 越界一点：2.0 度之上入定中阶。 */
    @Test
    fun aboveTwoDegreesFallsToCenter() {
        val result = host.classify(2.000000001)
        assertEquals(NeedleMagnetStepStage.CENTER, result.stage)
    }

    /** 边界归属：恰为 8.0 度归定中阶。 */
    @Test
    fun boundaryEightDegreesBelongsToCenter() {
        val result = host.classify(8.0)
        assertEquals(NeedleMagnetStepStage.CENTER, result.stage)
        assertTrue(result.boundaryHit)
    }

    /** 越界一点：8.0 度之上入磁化阶。 */
    @Test
    fun aboveEightDegreesFallsToMagnetize() {
        val result = host.classify(8.000000001)
        assertEquals(NeedleMagnetStepStage.MAGNETIZE, result.stage)
    }

    /** 边界归属：恰为 30.0 度归磁化阶。 */
    @Test
    fun boundaryThirtyDegreesBelongsToMagnetize() {
        val result = host.classify(30.0)
        assertEquals(NeedleMagnetStepStage.MAGNETIZE, result.stage)
        assertTrue(result.boundaryHit)
    }

    /** 越界一点：30.0 度之上入初装阶置针。 */
    @Test
    fun aboveThirtyDegreesFallsToSetNeedle() {
        val result = host.classify(30.000000001)
        assertEquals(NeedleMagnetStepStage.SET_NEEDLE, result.stage)
    }

    /** 符号保留：负偏角按绝对值落阶，原值带符号回填。 */
    @Test
    fun negativeErrorKeepsSign() {
        val result = host.classify(-1.0)
        assertEquals(NeedleMagnetStepStage.SEAL, result.stage)
        assertEquals(-1.0, result.signedError, 1e-9)
        assertEquals(1.0, result.absoluteError, 1e-9)
    }

    /** 非法入参：NaN 回 NaN 错误码，不抛异常。 */
    @Test
    fun nanErrorRejected() {
        val result = host.classify(Double.NaN)
        assertFalse(result.ok)
        assertEquals(NeedleMagnetStepCode.ERR_NAN.code, result.code)
    }

    /** 非法入参：无穷大回 Inf 错误码。 */
    @Test
    fun infiniteErrorRejected() {
        val result = host.classify(Double.POSITIVE_INFINITY)
        assertFalse(result.ok)
        assertEquals(NeedleMagnetStepCode.ERR_INF.code, result.code)
    }

    /** 内部偏角不记边界命中：1.0 度在封盘阶内，非边界件。 */
    @Test
    fun interiorErrorNotBoundary() {
        val result = host.classify(1.0)
        assertFalse(result.boundaryHit)
    }

    /** 幂等：同一偏角判两次，阶与标记一致。 */
    @Test
    fun classifyTwiceIdempotent() {
        assertTrue(host.sameInputTwice(12.0))
    }

    /** 下一阶提示：磁化阶的下一精阶为定中；终校阶提示已至终校。 */
    @Test
    fun nextStageHint() {
        val magnetized = host.classify(12.0)
        assertEquals("定中", host.nextStageHint(magnetized))
        val final = host.classify(0.2)
        assertEquals("已至终校", host.nextStageHint(final))
        assertEquals(3, host.stepsToFinal(magnetized))
    }

    /** 统计：阶分布按阶名累计，平均偏角只收成功判定。 */
    @Test
    fun statsStageDistribution() {
        val stats = NeedleMagnetStepStats()
        stats.record(host.classify(0.2))
        stats.record(host.classify(12.0))
        stats.record(host.classify(Double.NaN))
        val snap = stats.snapshot()
        assertEquals(3, snap.submissions)
        assertEquals(2, snap.successCount)
        assertEquals(1, snap.errorCount)
        assertEquals(1, stats.countOfStage(NeedleMagnetStepStage.CALIBRATE))
        assertEquals(1, stats.countOfStage(NeedleMagnetStepStage.MAGNETIZE))
        assertEquals((0.2 + 12.0) / 2.0, snap.averageAbsError, 1e-9)
    }
}
