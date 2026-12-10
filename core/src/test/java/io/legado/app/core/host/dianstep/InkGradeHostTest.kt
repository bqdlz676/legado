package io.legado.app.core.host.dianstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
}
