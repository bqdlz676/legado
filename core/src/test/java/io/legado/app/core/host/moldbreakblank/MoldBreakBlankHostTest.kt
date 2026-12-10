package io.legado.app.core.host.moldbreakblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 六种兜底 Host 单测：六类各返回确定对象，无 null、无异常，边界钳位逐案断言。 */
class MoldBreakBlankHostTest {

    private val host = MoldBreakBlankHost()
    private val stats = MoldBreakBlankStats()

    @Test
    fun `空篆模返回全零确定对象`() {
        val r = host.emptyMold()
        assertEquals(BlankKind.EMPTY_MOLD, r.kind)
        assertEquals(0.0, r.lineLengthMm, 1e-12)
        assertEquals(0.0, r.powderGrams, 1e-12)
        assertEquals(0.0, r.burnMinutes, 1e-12)
        assertEquals(0, r.pressTimes)
    }

    @Test
    fun `零槽宽粉量记零`() {
        val r = host.zeroGroove()
        assertEquals(BlankKind.ZERO_GROOVE, r.kind)
        assertEquals(0.0, r.grooveWidthMm, 1e-12)
        assertEquals(0.0, r.powderGrams, 1e-12)
    }

    @Test
    fun `负纹路总长钳位为零且标记修回`() {
        val r = host.negativeLineLength()
        assertEquals(BlankKind.NEGATIVE_LENGTH, r.kind)
        assertEquals(0.0, r.lineLengthMm, 1e-12)
        assertTrue(r.recovered)
    }

    @Test
    fun `全 NaN 替换默认样例并正常换算`() {
        val r = host.allNaN()
        assertEquals(BlankKind.ALL_NAN, r.kind)
        assertEquals(BlankConst.DEFAULT_DIAMETER, r.diameterMm, 1e-12)
        assertTrue(r.powderGrams > 0.0)
        assertTrue(r.burnMinutes > 0.0)
        assertTrue(r.recovered)
    }

    @Test
    fun `极巨输入钳位到上限`() {
        val r = host.oversized()
        assertEquals(BlankKind.OVER_LIMIT, r.kind)
        assertEquals(BlankConst.DIAMETER_MAX, r.diameterMm, 1e-12)
        assertEquals(BlankConst.LENGTH_MAX, r.lineLengthMm, 1e-12)
        assertEquals(BlankConst.WIDTH_MAX, r.grooveWidthMm, 1e-12)
    }

    @Test
    fun `极微输入钳位到下限`() {
        val r = host.undersized()
        assertEquals(BlankKind.UNDER_LIMIT, r.kind)
        assertEquals(BlankConst.DIAMETER_MIN, r.diameterMm, 1e-12)
        assertEquals(BlankConst.LENGTH_MIN, r.lineLengthMm, 1e-12)
        assertEquals(BlankConst.WIDTH_MIN, r.grooveWidthMm, 1e-12)
    }

    @Test
    fun `六类一次取齐各不相同`() {
        val six = host.allSix()
        assertEquals(6, six.size)
        assertEquals(6, six.map { it.kind }.toSet().size)
    }

    @Test
    fun `六类样例全部通过健全检查`() {
        assertTrue(host.allSix().all { host.sanityCheck(it) })
    }

    @Test
    fun `六类样例数值均为有限值`() {
        assertTrue(host.allSix().all {
            it.diameterMm.isFinite() && it.lineLengthMm.isFinite() && it.grooveWidthMm.isFinite()
        })
    }

    @Test
    fun `全 NaN 两次结果一致幂等`() {
        val a = host.allNaN()
        val b = host.allNaN()
        assertEquals(a.powderGrams, b.powderGrams, 1e-12)
        assertEquals(a.burnMinutes, b.burnMinutes, 1e-12)
    }

    @Test
    fun `空列表统计全零`() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0.0, s.averagePowder, 1e-12)
        assertEquals(0.0, stats.recoveredRate(emptyList()), 1e-12)
    }

    @Test
    fun `六类统计修回四条`() {
        val s = stats.summarizeAllSix()
        assertEquals(6, s.total)
        assertEquals(4, s.recoveredCount)
        assertEquals(6, s.sanityPassCount)
    }

    @Test
    fun `极巨燃时等于上限槽线除走火速率`() {
        val r = host.oversized()
        assertEquals(BlankConst.LENGTH_MAX / BlankConst.BURN_SPEED, r.burnMinutes, 1e-9)
    }

    @Test
    fun `负长再传负值仍钳零`() {
        val r = host.negativeLineLength(-50.0)
        assertEquals(0.0, r.lineLengthMm, 1e-12)
    }

    @Test
    fun `零槽宽遇 NaN 长度记零`() {
        val r = host.zeroGroove(Double.NaN)
        assertEquals(0.0, r.lineLengthMm, 1e-12)
        assertEquals(0.0, r.burnMinutes, 1e-12)
    }

    @Test
    fun `按类别计数正确`() {
        val six = host.allSix()
        assertEquals(1, stats.countByKind(six, BlankKind.ALL_NAN))
        assertEquals(1, stats.countByKind(six, BlankKind.EMPTY_MOLD))
    }

    @Test
    fun `修回率六类样例为三分之二`() {
        val six = host.allSix()
        assertEquals(4.0 / 6.0, stats.recoveredRate(six), 1e-9)
    }

    @Test
    fun `负粉量健全检查不通过`() {
        val bad = BlankResult(
            kind = BlankKind.EMPTY_MOLD,
            diameterMm = 0.0,
            lineLengthMm = 0.0,
            grooveWidthMm = 0.0,
            powderGrams = -1.0,
            burnMinutes = 0.0,
            pressTimes = 0,
            recovered = false,
            message = "构造的坏样例"
        )
        assertFalse(host.sanityCheck(bad))
    }

    @Test
    fun `六类均值非负`() {
        val s = stats.summarizeAllSix()
        assertTrue(s.averagePowder >= 0.0)
        assertTrue(s.averageMinutes >= 0.0)
    }

    @Test
    fun `极微粉量按下限槽线换算非负`() {
        val r = host.undersized()
        assertTrue(r.powderGrams >= 0.0)
        assertTrue(r.pressTimes >= 0)
    }

    @Test
    fun `severity breakdown groups six cases into three buckets`() {
        val six = host.allSix()
        val breakdown = stats.severityBreakdown(six)
        assertEquals(2, breakdown[DefectSeverity.EMPTY_STATE])
        assertEquals(3, breakdown[DefectSeverity.RECOVERABLE])
        assertEquals(1, breakdown[DefectSeverity.SAFE_FALLBACK])
    }

    @Test
    fun `recoverable and sanity pass rates on six samples`() {
        val six = host.allSix()
        assertEquals(0.5, stats.recoverableRate(six), 1e-9)
        assertEquals(1.0, stats.sanityPassRate(six), 1e-9)
    }

    @Test
    fun `math depth clamps and presses segment count`() {
        assertEquals(0.9, BlankMath.depth(1.5), 1e-12)
        assertEquals(5, BlankMath.presses(120.0))
        assertEquals(0, BlankMath.presses(0.0))
    }
}
