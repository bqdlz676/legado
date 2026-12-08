package io.legado.app.core.host.dingstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * dingstep 等级判定测试：覆盖五阶正常落位、四个等值阶界、0/1/极大/NaN 边界与幂等。
 * 等值归属口径：阶界值归上一阶，onBoundary 同时置真。
 */
class DingstepHostTest {

    private val host = DingstepHost()

    @Test
    fun lowScoreCommoner() {
        val result = host.resolve(0.4)
        assertEquals(StepTier.COMMONER, result.tier)
        assertEquals(StepError.OK, result.error)
    }

    @Test
    fun midLowScoreScholar() {
        val result = host.resolve(1.5)
        assertEquals(StepTier.SCHOLAR, result.tier)
    }

    @Test
    fun midScoreMinister() {
        val result = host.resolve(2.5)
        assertEquals(StepTier.MINISTER, result.tier)
    }

    @Test
    fun midHighScoreNoble() {
        val result = host.resolve(3.5)
        assertEquals(StepTier.NOBLE, result.tier)
    }

    @Test
    fun highScoreLord() {
        val result = host.resolve(6.0)
        assertEquals(StepTier.LORD, result.tier)
    }

    @Test
    fun boundaryOneScholarMarksBoundary() {
        val result = host.resolve(STEP_BOUNDARY_SCHOLAR)
        assertEquals(StepTier.SCHOLAR, result.tier)
        assertTrue(result.onBoundary)
    }

    @Test
    fun boundaryTwoMinister() {
        val result = host.resolve(STEP_BOUNDARY_MINISTER)
        assertEquals(StepTier.MINISTER, result.tier)
        assertTrue(result.onBoundary)
    }

    @Test
    fun boundaryThreeNoble() {
        val result = host.resolve(STEP_BOUNDARY_NOBLE)
        assertEquals(StepTier.NOBLE, result.tier)
        assertTrue(result.onBoundary)
    }

    @Test
    fun boundaryFourLord() {
        val result = host.resolve(STEP_BOUNDARY_LORD)
        assertEquals(StepTier.LORD, result.tier)
        assertTrue(result.onBoundary)
    }

    @Test
    fun `NaN 规格分归入缺测错误码`() {
        val result = host.resolve(Double.NaN)
        assertEquals(StepError.NAN_INPUT, result.error)
    }

    @Test
    fun negativeScoreFlaggedInvalid() {
        val result = host.resolve(-1.0)
        assertEquals(StepError.NEGATIVE, result.error)
    }

    @Test
    fun outOfRangeScoreFlagged() {
        val result = host.resolve(200.0)
        assertEquals(StepError.OUT_OF_RANGE, result.error)
    }

    @Test
    fun zeroScoreCommonerNoCrash() {
        val result = host.resolve(0.0)
        assertEquals(StepTier.COMMONER, result.tier)
        assertEquals(StepError.OK, result.error)
    }

    @Test
    fun repeatedResolveIdempotent() {
        val first = host.resolve(2.5)
        val second = host.resolve(2.5)
        assertEquals(first.tier, second.tier)
        assertEquals(first.onBoundary, second.onBoundary)
    }

    @Test
    fun `合法 rank 反查对应阶位`() {
        val result = host.resolveRank(3)
        assertEquals(StepTier.NOBLE, result.tier)
        assertEquals(StepError.OK, result.error)
    }

    @Test
    fun `越界 rank 兜底庶阶且记非法不崩`() {
        val result = host.resolveRank(9)
        assertEquals(StepTier.COMMONER, result.tier)
        assertEquals(StepError.OUT_OF_RANGE, result.error)
    }

    @Test
    fun `汇总平均 rank 只计有效落阶`() {
        val stats = DingstepStats().tally(
            listOf(
                host.resolve(0.4),
                host.resolve(4.0),
                host.resolve(-1.0)
            )
        )
        assertEquals(3, stats.total)
        assertEquals(2, stats.valid)
        assertEquals(1, stats.invalid)
    }

    @Test
    fun boundaryHitsCounted() {
        val stats = DingstepStats().tally(
            listOf(
                host.resolve(2.0),
                host.resolve(2.5)
            )
        )
        assertEquals(1, stats.boundaryHits)
    }

    // 对账 · 距阶界取上下界较小值；非法落阶回 NaN 不参与比较。
    @Test
    fun `distanceToBoundary valid and invalid nan`() {
        val mid = host.resolve(1.5)
        assertEquals(0.5, host.distanceToBoundary(mid), 1e-9)
        val bad = host.resolve(-1.0)
        assertTrue(Double.isNaN(host.distanceToBoundary(bad)))
    }

    // 对账 · 距阶界不足 0.05 记近界；非法落阶不记近界。
    @Test
    fun `nearBoundary flags close sample only when valid`() {
        val close = host.resolve(1.01)
        assertTrue(host.nearBoundary(close))
        val bad = host.resolve(-1.0)
        assertTrue(!host.nearBoundary(bad))
    }
}
