package io.legado.app.core.host.winchform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/**
 * 辘轳形制宿主测试：覆盖正常推算、几何量、边界归属、非法入参、幂等与统计聚合。
 */
class WinchformHostTest {

    private val host = WinchformHost()
    private val stats = WinchformStats()

    @Test
    fun normalCompute_isOk() {
        // 直径 0.4、摇柄 0.25、井深 10 米为可行形制，推算通过
        val result = host.compute(0.4, 0.25, 10.0)
        assertTrue(result.isOk)
        assertEquals(0, result.errorCode)
    }

    @Test
    fun circumference_equalsPiTimesDiameter() {
        // 周长 = π × 直径，直径 0.4 米对应周长 0.4π
        val result = host.compute(0.4, 0.25, 10.0)
        assertEquals(0.4 * PI, result.circumference, 1e-9)
        assertEquals(result.circumference, result.ropePerTurn, 1e-9)
    }

    @Test
    fun turns_depthDividedByPerTurn() {
        // 转数 = 井深 / 每转卷绳长，10 米深按 0.4π 周长折算
        val result = host.compute(0.4, 0.25, 10.0)
        assertEquals(10.0 / (0.4 * PI), result.turns, 1e-9)
        assertTrue(result.turns > 0.0)
    }

    @Test
    fun ropeLength_includesMargin() {
        // 绳长需求 = 提程 10 米 + 系留余量 0.5 米
        val result = host.compute(0.4, 0.25, 10.0)
        assertEquals(10.0 + WinchformConstants.ROPE_MARGIN_M, result.ropeLengthNeeded, 1e-9)
    }

    @Test
    fun volumePerTurn_positive() {
        // 每转提水量为满桶容量按转数分摊，可行形制下为正
        val result = host.compute(0.4, 0.25, 10.0)
        assertTrue(result.volumePerTurnL > 0.0)
        assertEquals(WinchformConstants.BUCKET_CAPACITY_L, result.bucketVolumeL, 1e-9)
    }

    @Test
    fun liftTime_positive() {
        // 整程耗时 = 转数 × 单转耗时，可行形制下为正
        val result = host.compute(0.4, 0.25, 10.0)
        assertTrue(result.liftTimeSeconds > 0.0)
    }

    @Test
    fun leverage_crankOverDrumRadius() {
        // 出力比 = 摇柄半径 / 卷筒半径，0.25 比 0.2 得 1.25
        val result = host.compute(0.4, 0.25, 10.0)
        assertEquals(1.25, result.leverageRatio, 1e-9)
    }

    @Test
    fun zeroDiameter_error3002() {
        // 直径为零：周长无法成立，记 3002，派生量兜底为 0.0
        val result = host.compute(0.0, 0.25, 10.0)
        assertFalse(result.isOk)
        assertEquals(3002, result.errorCode)
        assertEquals(0.0, result.turns, 1e-9)
    }

    @Test
    fun zeroCrank_error3003() {
        // 摇柄半径为零：出力比无意义，记 3003
        val result = host.compute(0.4, 0.0, 10.0)
        assertFalse(result.isOk)
        assertEquals(3003, result.errorCode)
    }

    @Test
    fun negativeDepth_error3004() {
        // 负井深按残误兜底，记 3004
        val result = host.compute(0.4, 0.25, -6.0)
        assertFalse(result.isOk)
        assertEquals(3004, result.errorCode)
    }

    @Test
    fun nanInput_error3001() {
        // NaN 最先拦截，记 3001，不允许 NaN 流进几何推算
        val result = host.compute(Double.NaN, 0.25, 10.0)
        assertFalse(result.isOk)
        assertEquals(3001, result.errorCode)
    }

    @Test
    fun hugeInput_error3005() {
        // 三项超上限记 3005，不抛异常
        val result = host.compute(5.0, 3.0, 300.0)
        assertFalse(result.isOk)
        assertEquals(3005, result.errorCode)
    }

    @Test
    fun tinyInput_error3006() {
        // 三项低于正向下限记 3006，视为零尺寸残误
        val result = host.compute(1e-9, 1e-9, 1e-9)
        assertFalse(result.isOk)
        assertEquals(3006, result.errorCode)
    }

    @Test
    fun computeTwice_isIdempotent() {
        // 幂等：同一组参数两次推算，派生量与错误码一致
        val first = host.compute(0.4, 0.25, 10.0)
        val second = host.compute(0.4, 0.25, 10.0)
        assertEquals(first.turns, second.turns, 1e-9)
        assertEquals(first.liftTimeSeconds, second.liftTimeSeconds, 1e-9)
        assertEquals(first.errorCode, second.errorCode)
    }

    @Test
    fun stats_emptySafe() {
        // 空清单：全零统计，均值为 0.0，不抛异常
        val summary = stats.empty()
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.averageTurns, 1e-9)
        assertEquals(0.0, summary.averageLeverage, 1e-9)
    }

    @Test
    fun stats_averagesOverTwoValid() {
        // 两则有效形制：均值按两条平均，残误条不摊入均值
        val results = host.computeAll(
            listOf(
                FormInput(0.4, 0.25, 10.0),
                FormInput(0.5, 0.3, 16.0)
            )
        )
        val summary = stats.summarize(results)
        assertEquals(2, summary.total)
        assertEquals(2, summary.validCount)
        assertTrue(summary.averageTurns > 0.0)
        assertTrue(summary.averageLeverage > 0.0)
    }

    @Test
    fun compare_leftMoreLeveraged() {
        // 出力比高者判为 left；无效条目对照记持平
        val left = host.compute(0.4, 0.35, 10.0)
        val right = host.compute(0.4, 0.2, 10.0)
        val comparison = host.compare(left, right)
        assertEquals("left", comparison.betterId)
    }

    @Test
    fun invalidResult_safeFieldsZero() {
        // 非法结果派生量均为 0.0，无 null 逃逸
        val result = host.compute(0.0, 0.0, -1.0)
        assertEquals(0.0, result.circumference, 1e-9)
        assertEquals(0.0, result.liftTimeSeconds, 1e-9)
        assertEquals(0.0, result.leverageRatio, 1e-9)
    }

    // 主路径：三项恰为正向下限 1e-6 等号，不判低于下限，合法通过。
    @Test
    fun minPositiveEqualBoundsValid() {
        val result = host.compute(
            WinchformConstants.MIN_POSITIVE_M,
            WinchformConstants.MIN_POSITIVE_M,
            WinchformConstants.MIN_POSITIVE_M
        )
        assertTrue(result.isOk)
        assertEquals(0, result.errorCode)
    }

    // 边界：三项恰为形制上限 2.0 / 1.5 / 200.0 等号，不判超上限，合法通过。
    @Test
    fun maxEqualBoundsValid() {
        val result = host.compute(
            WinchformConstants.MAX_DIAMETER_M,
            WinchformConstants.MAX_CRANK_M,
            WinchformConstants.MAX_DEPTH_M
        )
        assertTrue(result.isOk)
        assertEquals(0, result.errorCode)
    }
}
