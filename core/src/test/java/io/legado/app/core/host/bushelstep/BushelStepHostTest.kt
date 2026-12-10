package io.legado.app.core.host.bushelstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * BushelStepHost 单元测试：五阶正常落阶、边界等值归属、非法入参、
 * 幂等、空态统计。JUnit4。
 */
class BushelStepHostTest {

    private val host = BushelStepHost()

    /** 忽阶：1e-7 落在 [0, 1e-6)。 */
    @Test
    fun classifyHuTier() {
        val result = host.classify(1e-7)
        assertTrue(result.ok)
        assertEquals(BushelStepTier.HU.index, result.tierIndex)
        assertEquals("忽", result.tierLabel)
    }

    /** 丝阶：1e-5 落在 [1e-6, 1e-4)。 */
    @Test
    fun classifySiTier() {
        val result = host.classify(1e-5)
        assertTrue(result.ok)
        assertEquals(BushelStepTier.SI.index, result.tierIndex)
    }

    /** 毫阶：1e-3 落在 [1e-4, 1e-2)。 */
    @Test
    fun classifyHaoTier() {
        val result = host.classify(1e-3)
        assertTrue(result.ok)
        assertEquals(BushelStepTier.HAO.index, result.tierIndex)
    }

    /** 分阶：0.05 落在 [1e-2, 1.0)。 */
    @Test
    fun classifyFenTier() {
        val result = host.classify(0.05)
        assertTrue(result.ok)
        assertEquals(BushelStepTier.FEN.index, result.tierIndex)
    }

    /** 斗阶：2.0 落在 [1.0, +∞)。 */
    @Test
    fun classifyDouTier() {
        val result = host.classify(2.0)
        assertTrue(result.ok)
        assertEquals(BushelStepTier.DOU.index, result.tierIndex)
    }

    /** 边界等值归属：1e-6 归上一阶丝，不归忽。 */
    @Test
    fun boundaryLowerOfSiBelongsToSi() {
        val result = host.classify(1e-6)
        assertTrue(result.ok)
        assertEquals(BushelStepTier.SI.index, result.tierIndex)
        assertTrue(result.onBoundary)
        assertEquals("lower", result.boundarySide)
    }

    /** 边界等值归属：1e-4 归毫。 */
    @Test
    fun boundaryLowerOfHaoBelongsToHao() {
        val result = host.classify(1e-4)
        assertEquals(BushelStepTier.HAO.index, result.tierIndex)
    }

    /** 边界等值归属：1e-2 归分。 */
    @Test
    fun boundaryLowerOfFenBelongsToFen() {
        val result = host.classify(1e-2)
        assertEquals(BushelStepTier.FEN.index, result.tierIndex)
    }

    /** 边界等值归属：1.0 归斗。 */
    @Test
    fun boundaryLowerOfDouBelongsToDou() {
        val result = host.classify(1.0)
        assertEquals(BushelStepTier.DOU.index, result.tierIndex)
    }

    /** 零值：0.0 是忽阶下界含点，归入忽阶。 */
    @Test
    fun zeroBelongsToHu() {
        val result = host.classify(0.0)
        assertTrue(result.ok)
        assertEquals(BushelStepTier.HU.index, result.tierIndex)
    }

    /** 非法入参：NaN 无法比较，返回浮点错误码。 */
    @Test
    fun nanRejected() {
        val result = host.classify(Double.NaN)
        assertFalse(result.ok)
        assertEquals(BushelStepCode.ERR_NAN.code, result.code)
    }

    /** 非法入参：正无穷不并入斗阶，单独拦截。 */
    @Test
    fun positiveInfiniteRejected() {
        val result = host.classify(Double.POSITIVE_INFINITY)
        assertEquals(BushelStepCode.ERR_INFINITE.code, result.code)
    }

    /** 非法入参：负无穷同样按无穷拦截。 */
    @Test
    fun negativeInfiniteRejected() {
        val result = host.classify(Double.NEGATIVE_INFINITY)
        assertEquals(BushelStepCode.ERR_INFINITE.code, result.code)
    }

    /** 非法入参：负值无对应阶。 */
    @Test
    fun negativeValueRejected() {
        val result = host.classify(-0.01)
        assertEquals(BushelStepCode.ERR_NEGATIVE.code, result.code)
    }

    /** 幂等：同一量值判定两次，阶位与边界标记一致。 */
    @Test
    fun classifyIsIdempotent() {
        assertTrue(host.sameInputTwice(0.003))
        assertTrue(host.sameInputTwice(Double.NaN))
    }

    /** 统计：逐阶计数正确，非法条目单列。 */
    @Test
    fun statsCountPerTier() {
        val stats = BushelStepStats()
        stats.recordAll(host.classifyAll(listOf(1e-7, 1e-5, 0.05, 2.0, -1.0)))
        val snap = stats.snapshot()
        assertEquals(5, snap.total)
        assertEquals(4, snap.okCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(1, snap.tierCount(BushelStepTier.HU.index))
        assertEquals(1, snap.tierCount(BushelStepTier.SI.index))
        assertEquals(1, snap.tierCount(BushelStepTier.FEN.index))
        assertEquals(1, snap.tierCount(BushelStepTier.DOU.index))
    }

    /** 空态：无记录时统计快照各项回落零值。 */
    @Test
    fun statsEmptyState() {
        val snap = BushelStepStats().snapshot()
        assertTrue(snap.isEmpty())
        assertEquals(0.0, snap.passRate, 1e-9)
        assertEquals(-1, snap.lastTierIndex)
    }

    /** 相邻阶查询：毫阶的上一阶是丝，下一阶是分。 */
    @Test
    fun neighborOfHao() {
        val (prev, next) = host.neighborOf(BushelStepTier.HAO.index)
        assertEquals(BushelStepTier.SI, prev)
        assertEquals(BushelStepTier.FEN, next)
    }

    /** 阶位内位置比例：分阶 [0.01,1.0) 中点对应量值 0.505，位置比例 0.5。 */
    @Test
    fun positionInTierMiddle() {
        val result = host.classify(0.505)
        assertEquals(0.5, result.positionInTier(), 1e-9)
    }
}
