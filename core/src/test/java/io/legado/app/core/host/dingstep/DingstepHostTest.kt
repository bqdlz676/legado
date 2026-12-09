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
    fun 低分落庶阶() {
        val result = host.resolve(0.4)
        assertEquals(StepTier.COMMONER, result.tier)
        assertEquals(StepError.OK, result.error)
    }

    @Test
    fun 中低分落士阶() {
        val result = host.resolve(1.5)
        assertEquals(StepTier.SCHOLAR, result.tier)
    }

    @Test
    fun 中分落大夫阶() {
        val result = host.resolve(2.5)
        assertEquals(StepTier.MINISTER, result.tier)
    }

    @Test
    fun 中高分落卿阶() {
        val result = host.resolve(3.5)
        assertEquals(StepTier.NOBLE, result.tier)
    }

    @Test
    fun 高分落诸侯阶() {
        val result = host.resolve(6.0)
        assertEquals(StepTier.LORD, result.tier)
    }

    @Test
    fun 阶界一归士阶并标记踩界() {
        val result = host.resolve(STEP_BOUNDARY_SCHOLAR)
        assertEquals(StepTier.SCHOLAR, result.tier)
        assertTrue(result.onBoundary)
    }

    @Test
    fun 阶界二归大夫阶() {
        val result = host.resolve(STEP_BOUNDARY_MINISTER)
        assertEquals(StepTier.MINISTER, result.tier)
        assertTrue(result.onBoundary)
    }

    @Test
    fun 阶界三归卿阶() {
        val result = host.resolve(STEP_BOUNDARY_NOBLE)
        assertEquals(StepTier.NOBLE, result.tier)
        assertTrue(result.onBoundary)
    }

    @Test
    fun 阶界四归诸侯阶() {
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
    fun 负规格分归入非法错误码() {
        val result = host.resolve(-1.0)
        assertEquals(StepError.NEGATIVE, result.error)
    }

    @Test
    fun 超量程极大分归入越界错误码() {
        val result = host.resolve(200.0)
        assertEquals(StepError.OUT_OF_RANGE, result.error)
    }

    @Test
    fun 零分落庶阶不抛异常() {
        val result = host.resolve(0.0)
        assertEquals(StepTier.COMMONER, result.tier)
        assertEquals(StepError.OK, result.error)
    }

    @Test
    fun 同一规格分两次落阶幂等相等() {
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
    fun 踩界次数按结果累计() {
        val stats = DingstepStats().tally(
            listOf(
                host.resolve(2.0),
                host.resolve(2.5)
            )
        )
        assertEquals(1, stats.boundaryHits)
    }
}
