package io.legado.app.core.host.dianstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 五阶切分验收：五阶落点 / 边界等值归属 / 非法入参 / 幂等逐分支覆盖。 */
class InkGradeHostTest {

    private val host = InkGradeHost()

    @Test
    fun `零点九落焦阶`() {
        assertEquals(InkGrade.JIAO, host.analyze(ConcentrationInput(0.9)).stats.grade)
    }

    @Test
    fun `零点七五落浓阶`() {
        assertEquals(InkGrade.NONG, host.analyze(ConcentrationInput(0.75)).stats.grade)
    }

    @Test
    fun `零点五五落重阶`() {
        assertEquals(InkGrade.ZHONG, host.analyze(ConcentrationInput(0.55)).stats.grade)
    }

    @Test
    fun `零点三五落淡阶`() {
        assertEquals(InkGrade.DAN, host.analyze(ConcentrationInput(0.35)).stats.grade)
    }

    @Test
    fun `零点一落清阶`() {
        assertEquals(InkGrade.QING, host.analyze(ConcentrationInput(0.1)).stats.grade)
    }

    @Test
    fun `边界零点八五归属焦阶上闭`() {
        assertEquals(InkGrade.JIAO, host.analyze(ConcentrationInput(0.85)).stats.grade)
    }

    @Test
    fun `边界零点六五归属浓阶上闭`() {
        assertEquals(InkGrade.NONG, host.analyze(ConcentrationInput(0.65)).stats.grade)
    }

    @Test
    fun `边界零点四五归属重阶上闭`() {
        assertEquals(InkGrade.ZHONG, host.analyze(ConcentrationInput(0.45)).stats.grade)
    }

    @Test
    fun `边界零点二五归属淡阶上闭`() {
        assertEquals(InkGrade.DAN, host.analyze(ConcentrationInput(0.25)).stats.grade)
    }

    @Test
    fun `NaN 浓度返回 NaN 码且快照非空`() {
        val result = host.analyze(ConcentrationInput(Double.NaN))
        assertEquals(StepErrorCode.VALUE_NAN, result.code)
        assertNotNull(result.stats)
    }

    @Test
    fun `浓度大于一返回越界码`() {
        val result = host.analyze(ConcentrationInput(1.2))
        assertEquals(StepErrorCode.VALUE_OUT_OF_RANGE, result.code)
    }

    @Test
    fun `浓度小于零返回越界码`() {
        val result = host.analyze(ConcentrationInput(-0.1))
        assertEquals(StepErrorCode.VALUE_OUT_OF_RANGE, result.code)
    }

    @Test
    fun `浓度零落清阶`() {
        assertEquals(InkGrade.QING, host.analyze(ConcentrationInput(0.0)).stats.grade)
    }

    @Test
    fun `浓度一落焦阶`() {
        assertEquals(InkGrade.JIAO, host.analyze(ConcentrationInput(1.0)).stats.grade)
    }

    @Test
    fun `同一浓度重复判定同阶即幂等`() {
        val first = host.analyze(ConcentrationInput(0.55)).stats
        val second = host.analyze(ConcentrationInput(0.55)).stats
        assertEquals(first.grade, second.grade)
    }

    @Test
    fun `阶标签与阶序号一致`() {
        val stats = host.analyze(ConcentrationInput(0.75)).stats
        assertEquals("浓", stats.label)
        assertEquals(InkGrade.NONG.ord, stats.gradeOrd())
    }

    @Test
    fun `变浓趋势相对上一帧记为更浓`() {
        host.analyze(ConcentrationInput(0.2))
        val stats = host.analyze(ConcentrationInput(0.8)).stats
        assertEquals(GradeTrend.DENSER, stats.trend)
    }

    @Test
    fun `阶表计数序列与浓阶阶内字段`() {
        assertEquals(5, host.gradeCount())
        assertEquals(6, host.boundaryCount())
        assertEquals(listOf("焦", "浓", "重", "淡", "清"), host.gradeSequence())
        val s = host.analyze(ConcentrationInput(0.75)).stats
        assertEquals(0.5, s.positionInBand, 1e-9)
        assertEquals(0.20, s.bandWidth, 1e-9)
        assertEquals(0.75, s.bandCenter, 1e-9)
        assertEquals(0.10, s.marginToDenser, 1e-9)
        assertEquals(0.10, s.marginToLighter(), 1e-9)
        assertEquals("焦", s.denserLabel)
        assertEquals("重", s.lighterLabel)
        assertEquals(BandPosition.MID, s.bandPosition)
        assertFalse(s.nearBoundary)
        assertFalse(s.extreme)
    }

    @Test
    fun `顶阶底阶邻阶与当前帧取值`() {
        assertTrue(host.analyze(ConcentrationInput(0.9)).stats.isTopGrade())
        assertFalse(host.analyze(ConcentrationInput(0.9)).stats.hasDenserNeighbor())
        val low = host.analyze(ConcentrationInput(0.1)).stats
        assertTrue(low.isBottomGrade())
        assertFalse(low.hasLighterNeighbor())
        assertEquals(0.1, host.currentConcentration(), 1e-9)
        assertEquals("0-清", host.currentOrdinalName())
        assertEquals(InkGrade.QING, host.lastGrade())
    }

    @Test
    fun `模型邻阶间距边界与钳值`() {
        assertEquals(0.20, InkGrade.NONG.bandWidth(), 1e-9)
        assertEquals(0.75, InkGrade.NONG.bandCenter(), 1e-9)
        assertEquals(InkGrade.JIAO, InkGrade.NONG.nextDenser())
        assertEquals(InkGrade.ZHONG, InkGrade.NONG.nextLighter())
        assertEquals(1, InkGrade.JIAO.ordinalGap(InkGrade.NONG))
        assertTrue(ConcentrationInput(0.65).isBoundary())
        assertEquals(0.10, ConcentrationInput(0.75).distanceTo(0.65), 1e-9)
        assertEquals(1.0, ConcentrationInput(1.2).clampedValue(), 1e-9)
        assertTrue(ConcentrationInput(0.95).isExtremeThick())
        assertTrue(ConcentrationInput(0.03).isExtremeThin())
    }

    @Test
    fun `回升差值记为更浓`() {
        host.analyze(ConcentrationInput(0.2))
        val s = host.analyze(ConcentrationInput(0.8)).stats
        assertTrue(s.rising())
        assertEquals(0.6, s.concentrationDelta, 1e-9)
    }
}
