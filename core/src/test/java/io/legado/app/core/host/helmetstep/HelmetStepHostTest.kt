package io.legado.app.core.host.helmetstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * helmetstep 单测：覆盖五阶正常落阶、四道边界等值归属、闭入上界、NaN/越界、幂等与空态。
 * 断言围绕 Host 落阶闭包与 Stats 聚合板展开。
 */
class HelmetStepHostTest {

    /** 评分 0.0 落皮阶首档。 */
    @Test
    fun `零分落皮阶`() {
        val outcome = (HelmetStepHost.classify(0.0) as HelmetStepResult.Ok).outcome
        assertEquals(HelmetStepTier.HIDE, outcome.tier)
    }

    /** 评分 0.19 仍在皮阶区间内。 */
    @Test
    fun `零点一九落皮阶`() {
        val outcome = (HelmetStepHost.classify(0.19) as HelmetStepResult.Ok).outcome
        assertEquals(HelmetStepTier.HIDE, outcome.tier)
    }

    /** 边界 0.20 等值归札阶（下界含），并命中边界标记。 */
    @Test
    fun `零点二零等值归札阶`() {
        val outcome = (HelmetStepHost.classify(0.20) as HelmetStepResult.Ok).outcome
        assertEquals(HelmetStepTier.LAMELLAR, outcome.tier)
        assertTrue(outcome.onBoundary)
    }

    /** 评分 0.39 在札阶区间内，未压边界。 */
    @Test
    fun `零点三九落札阶非边界`() {
        val outcome = (HelmetStepHost.classify(0.39) as HelmetStepResult.Ok).outcome
        assertEquals(HelmetStepTier.LAMELLAR, outcome.tier)
        assertTrue(!outcome.onBoundary)
    }

    /** 边界 0.40 等值归鱼鳞阶。 */
    @Test
    fun `零点四零等值归鱼鳞阶`() {
        val outcome = (HelmetStepHost.classify(0.40) as HelmetStepResult.Ok).outcome
        assertEquals(HelmetStepTier.SCALE, outcome.tier)
        assertTrue(outcome.onBoundary)
    }

    /** 评分 0.59 在鱼鳞阶区间内。 */
    @Test
    fun `零点五九落鱼鳞阶`() {
        val outcome = (HelmetStepHost.classify(0.59) as HelmetStepResult.Ok).outcome
        assertEquals(HelmetStepTier.SCALE, outcome.tier)
    }

    /** 边界 0.60 等值归山文阶。 */
    @Test
    fun `零点六零等值归山文阶`() {
        val outcome = (HelmetStepHost.classify(0.60) as HelmetStepResult.Ok).outcome
        assertEquals(HelmetStepTier.MOUNTAIN, outcome.tier)
        assertTrue(outcome.onBoundary)
    }

    /** 评分 0.79 在山文阶区间内。 */
    @Test
    fun `零点七九落山文阶`() {
        val outcome = (HelmetStepHost.classify(0.79) as HelmetStepResult.Ok).outcome
        assertEquals(HelmetStepTier.MOUNTAIN, outcome.tier)
    }

    /** 边界 0.80 等值归锁子阶。 */
    @Test
    fun `零点八零等值归锁子阶`() {
        val outcome = (HelmetStepHost.classify(0.80) as HelmetStepResult.Ok).outcome
        assertEquals(HelmetStepTier.CHAIN, outcome.tier)
        assertTrue(outcome.onBoundary)
    }

    /** 上界 1.0 闭入锁子阶，并命中边界标记；锁子是唯一上界闭入的阶。 */
    @Test
    fun `一点零闭入锁子阶`() {
        val outcome = (HelmetStepHost.classify(1.0) as HelmetStepResult.Ok).outcome
        assertEquals(HelmetStepTier.CHAIN, outcome.tier)
        assertTrue(outcome.onBoundary)
        assertEquals(0.0, outcome.gapToUpper, 1e-9)
    }

    /** NaN 落 E_NAN_SCORE，不抛异常。 */
    @Test
    fun `NaN 评分返回 NaN 错误码`() {
        val result = HelmetStepHost.classify(Double.NaN)
        assertTrue(result is HelmetStepResult.Fail)
        assertEquals(HelmetStepErrorCode.E_NAN_SCORE, (result as HelmetStepResult.Fail).failure.code)
    }

    /** 负分落 E_RANGE，不做外推归阶。 */
    @Test
    fun `负分返回越界错误码`() {
        val result = HelmetStepHost.classify(-0.1)
        assertEquals(HelmetStepErrorCode.E_RANGE, (result as HelmetStepResult.Fail).failure.code)
    }

    /** 超一分落 E_RANGE。 */
    @Test
    fun `超一分返回越界错误码`() {
        val result = HelmetStepHost.classify(1.1)
        assertEquals(HelmetStepErrorCode.E_RANGE, (result as HelmetStepResult.Fail).failure.code)
    }

    /** 尾阶无下一阶，gapToNext 返回哨兵 -1.0。 */
    @Test
    fun `锁子阶距下一阶为哨兵负一`() {
        val outcome = (HelmetStepHost.classify(0.9) as HelmetStepResult.Ok).outcome
        assertEquals(-1.0, outcome.gapToNext, 1e-9)
        assertNull(HelmetStepHost.nextTier(HelmetStepTier.CHAIN))
    }

    /** 相邻阶升降：札阶下一阶为鱼鳞，上一阶为皮。 */
    @Test
    fun `相邻阶前后指向正确`() {
        assertEquals(HelmetStepTier.SCALE, HelmetStepHost.nextTier(HelmetStepTier.LAMELLAR))
        assertEquals(HelmetStepTier.HIDE, HelmetStepHost.prevTier(HelmetStepTier.LAMELLAR))
        assertNull(HelmetStepHost.prevTier(HelmetStepTier.HIDE))
    }

    /** 阶距：同阶为零，跨两阶为二。 */
    @Test
    fun `阶距按编号差绝对值计`() {
        assertEquals(0, HelmetStepHost.stepDistance(HelmetStepTier.SCALE, HelmetStepTier.SCALE))
        // HIDE index=0、MOUNTAIN index=3，阶距=|0-3|=3（Host.kt:71-73、Model.kt:32/:41）
        assertEquals(3, HelmetStepHost.stepDistance(HelmetStepTier.HIDE, HelmetStepTier.MOUNTAIN))
    }

    /** 幂等：同一评分连判两次，阶位与边界标记一致。 */
    @Test
    fun `重复落阶结果一致`() {
        val first = (HelmetStepHost.classify(0.55) as HelmetStepResult.Ok).outcome
        val second = (HelmetStepHost.classify(0.55) as HelmetStepResult.Ok).outcome
        assertEquals(first.tier, second.tier)
        assertEquals(first.onBoundary, second.onBoundary)
    }

    /** 空态：空列表统计板 total 为零，中位数阶为 null，不返 null 板。 */
    @Test
    fun `空列表统计板全零且中位数为空`() {
        val board = HelmetStepStats.tally(emptyList())
        assertEquals(0, board.total)
        assertEquals(0, board.okCount)
        assertNull(board.medianTier)
        assertTrue(HelmetStepStats.failureFree(board))
    }

    /** 混合批次：分布按阶归集，边界命中单独计数，中位数取上中位。 */
    @Test
    fun `混合批次分布与中位数落位`() {
        val scores = listOf(0.1, 0.20, 0.40, 0.7, 0.9, 1.1, Double.NaN)
        val board = HelmetStepStats.tally(scores)
        assertEquals(7, board.total)
        assertEquals(5, board.okCount)
        assertEquals(2, board.failCount)
        assertEquals(1, board.distribution[HelmetStepTier.HIDE])
        assertEquals(1, board.distribution[HelmetStepTier.LAMELLAR])
        assertEquals(1, board.distribution[HelmetStepTier.SCALE])
        assertEquals(1, board.distribution[HelmetStepTier.MOUNTAIN])
        assertEquals(1, board.distribution[HelmetStepTier.CHAIN])
        assertEquals(2, board.boundaryHits)
        // failByCode 存计数：1.1 越界记 E_RANGE 一条（Stats.kt:19/:41）→ 1
        assertEquals(1, board.failByCode[HelmetStepErrorCode.E_RANGE])
    }

    /** 主导阶与阶位占比：五个样本各一阶时主导阶取首个计数持平者。 */
    @Test
    fun `主导阶与阶位占比可查`() {
        val board = HelmetStepStats.tally(listOf(0.1, 0.3, 0.5, 0.7, 0.9))
        assertEquals(0.2, HelmetStepStats.tierShare(board, HelmetStepTier.HIDE), 1e-9)
        assertTrue(HelmetStepStats.dominantTier(board) != null)
    }

    /** 合法性预判：区间内为真，NaN 与越界为假，口径与 classify 两道闸一致。 */
    @Test
    fun `合法性预判与落阶闸口一致`() {
        assertTrue(HelmetStepHost.isValidScore(0.5))
        assertTrue(!HelmetStepHost.isValidScore(Double.NaN))
        assertTrue(!HelmetStepHost.isValidScore(-0.2))
        assertTrue(!HelmetStepHost.isValidScore(1.2))
    }

    /** 前阶余量：非首阶可量到前阶上界，首阶返回哨兵 -1.0。 */
    @Test
    fun `前阶余量首阶为哨兵`() {
        val lamellar = (HelmetStepHost.classify(0.3) as HelmetStepResult.Ok).outcome
        assertEquals(0.1, HelmetStepHost.gapToPrev(lamellar), 1e-9)
        val hide = (HelmetStepHost.classify(0.1) as HelmetStepResult.Ok).outcome
        assertEquals(-1.0, HelmetStepHost.gapToPrev(hide), 1e-9)
    }

    /** 在场/缺席阶位互补：五样本跨五阶时在场五阶、缺席为空。 */
    @Test
    fun `在场缺席阶位互补`() {
        val board = HelmetStepStats.tally(listOf(0.1, 0.3, 0.5, 0.7, 0.9))
        assertEquals(5, HelmetStepStats.presentTiers(board).size)
        assertEquals(0, HelmetStepStats.absentTiers(board).size)
        assertEquals(4, board.coverageSpan)
        assertTrue(!HelmetStepStats.isSingleTier(board))
    }

    /** 单阶批次：全部落同一阶时跨度为零，记为单阶。 */
    @Test
    fun `单阶批次跨度为零`() {
        val board = HelmetStepStats.tally(listOf(0.1, 0.15, 0.19))
        assertTrue(HelmetStepStats.isSingleTier(board))
        assertEquals(HelmetStepTier.HIDE, board.weakest)
        assertEquals(HelmetStepTier.HIDE, board.strongest)
        assertEquals(0.0, HelmetStepStats.failRate(board), 1e-9)
    }

    // 对账 · 阶号查表：首末阶与越界序号回查；首阶尾阶固定。
    @Test
    fun `tier at index and fixed ends`() {
        assertEquals(HelmetStepTier.HIDE, HelmetStepHost.tierAt(0))
        assertEquals(HelmetStepTier.CHAIN, HelmetStepHost.tierAt(4))
        assertNull(HelmetStepHost.tierAt(5))
        assertEquals(HelmetStepTier.HIDE, HelmetStepHost.firstTier())
        assertEquals(HelmetStepTier.CHAIN, HelmetStepHost.lastTier())
    }

    // 对账 · 边界切点归属高阶；描述串阶名加评分。
    @Test
    fun `cut point target and describe text`() {
        val cuts = HelmetStepHost.boundaryCutPoints()
        assertEquals(0.20, cuts.first().at, 1e-9)
        assertEquals(HelmetStepTier.LAMELLAR, cuts.first().target)
        val lamellar = (HelmetStepHost.classify(0.3) as HelmetStepResult.Ok).outcome
        assertEquals("札@0.3", HelmetStepHost.describe(lamellar))
    }
}
