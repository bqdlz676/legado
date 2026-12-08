package io.legado.app.core.host.kiteframeform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * kiteframeform 形制推算单测。
 * 覆盖：正常推算、边界（0/1/极大/NaN）、非法入参、幂等、空态、等值归属。
 */
class FormHostTest {

    private val host = FormHost()
    private val stats = FormStatsHost()

    @Test
    fun `正常形制推算通过且字段非负`() {
        val r = host.assess(FormParams(2.0, 5, 45.0))
        assertTrue(r.ok)
        assertEquals(FORM_CODE_OK, r.code)
        assertTrue(r.windArea > 0.0)
        assertTrue(r.paperArea > 0.0)
        assertTrue(r.lineLengthM > 0.0)
    }

    @Test
    fun `受风面积随迎风角增大而增大`() {
        val low = host.assess(FormParams(2.0, 5, 20.0))
        val high = host.assess(FormParams(2.0, 5, 70.0))
        assertTrue(high.windArea > low.windArea)
    }

    @Test
    fun `用纸面积大于名义翼面且含折边余量`() {
        val r = host.assess(FormParams(1.6, 4, 60.0))
        assertTrue(r.paperArea > r.windArea)
    }

    @Test
    fun `翼展为零判非法不抛异常`() {
        val r = host.assess(FormParams(0.0, 5, 45.0))
        assertFalse(r.ok)
        assertEquals(FORM_CODE_WINGSPAN, r.code)
        assertEquals(0.0, r.windArea, 0.0)
    }

    @Test
    fun `负翼展判非法`() {
        val r = host.assess(FormParams(-1.0, 5, 45.0))
        assertEquals(FORM_CODE_WINGSPAN, r.code)
    }

    @Test
    fun `骨数为零触发除零保护`() {
        val r = host.assess(FormParams(2.0, 0, 45.0))
        assertEquals(FORM_CODE_RIB, r.code)
        assertEquals(0.0, r.paperArea, 0.0)
    }

    @Test
    fun `骨数为负判非法`() {
        val r = host.assess(FormParams(2.0, -3, 45.0))
        assertEquals(FORM_CODE_RIB, r.code)
    }

    @Test
    fun `负迎风角判非法`() {
        val r = host.assess(FormParams(2.0, 5, -10.0))
        assertEquals(FORM_CODE_ANGLE, r.code)
    }

    @Test
    fun `超九十度迎风角判非法`() {
        val r = host.assess(FormParams(2.0, 5, 120.0))
        assertEquals(FORM_CODE_ANGLE, r.code)
    }

    @Test
    fun `翼展 NaN 单独成码`() {
        val r = host.assess(FormParams(Double.NaN, 5, 45.0))
        assertEquals(FORM_CODE_NAN, r.code)
    }

    @Test
    fun `迎风角 NaN 单独成码`() {
        val r = host.assess(FormParams(2.0, 5, Double.NaN))
        assertEquals(FORM_CODE_NAN, r.code)
    }

    @Test
    fun `零度迎风角垂直受风分量为零`() {
        assertEquals(0.0, host.windFactorOf(0.0), 1e-12)
    }

    @Test
    fun `九十度迎风角垂直受风分量取满`() {
        assertEquals(1.0, host.windFactorOf(90.0), 1e-12)
    }

    @Test
    fun `超上限翼展判非法`() {
        val r = host.assess(FormParams(50.0, 6, 45.0))
        assertEquals(FORM_CODE_WINGSPAN, r.code)
    }

    @Test
    fun `同入参重复推算结果一致即幂等`() {
        val p = FormParams(2.2, 6, 50.0)
        assertEquals(host.assess(p), host.assess(p))
    }

    @Test
    fun `批量推算单条非法不影响其他条`() {
        val list = listOf(
            FormParams(2.0, 5, 45.0),
            FormParams(0.0, 5, 45.0),
            FormParams(1.8, 4, 30.0)
        )
        val out = host.assessAll(list)
        assertEquals(3, out.size)
        assertEquals(2, out.count { it.ok })
    }

    @Test
    fun `空批统计回零值`() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0.0, s.avgWindArea, 0.0)
        assertEquals(0.0, s.maxWindArea, 0.0)
    }

    @Test
    fun `统计区分有效与非法条数`() {
        val out = host.assessAll(
            listOf(
                FormParams(2.0, 5, 45.0),
                FormParams(1.5, 3, 60.0),
                FormParams(0.0, 5, 45.0)
            )
        )
        val s = stats.summarize(out)
        assertEquals(3, s.total)
        assertEquals(2, s.valid)
        assertEquals(1, s.invalid)
    }

    @Test
    fun `合格率按有效条计算`() {
        val out = host.assessAll(
            listOf(
                FormParams(2.0, 5, 45.0),
                FormParams(-1.0, 5, 45.0)
            )
        )
        assertEquals(0.5, stats.passRate(out), 1e-12)
    }

    @Test
    fun `错误码分组统计可追溯`() {
        val out = host.assessAll(
            listOf(
                FormParams(0.0, 5, 45.0),
                FormParams(2.0, 0, 45.0)
            )
        )
        val by = stats.countByCode(out)
        assertEquals(1, by[FORM_CODE_WINGSPAN])
        assertEquals(1, by[FORM_CODE_RIB])
    }

    @Test
    fun `用纸张数向上取整备料`() {
        assertEquals(2, host.paperSheetsNeeded(0.25))
        assertEquals(0, host.paperSheetsNeeded(0.0))
    }

    @Test
    fun `双线提线总长为单根两倍`() {
        val single = host.lineLengthOf(2.0, 45.0)
        assertEquals(single * 2.0, host.twinLineLength(2.0, 45.0), 1e-12)
    }

    @Test
    fun `骨数密度为翼展除以骨数`() {
        assertEquals(0.5, host.ribDensity(2.0, 4), 1e-12)
    }

    @Test
    fun `空批用纸受风比回基准余量`() {
        assertEquals(1.08, stats.paperToWindRatio(emptyList()), 1e-12)
    }

    @Test
    fun `空批最小受风面积归零`() {
        assertEquals(0.0, stats.minWindArea(emptyList()), 1e-12)
    }

    @Test
    fun `用纸面积反算含折边余量`() {
        assertEquals(1.62, host.paperAreaOf(1.5), 1e-12)
    }

    @Test
    fun `range predicates boundaries`() {
        assertTrue(host.isWingspanInRange(0.05))
        assertFalse(host.isWingspanInRange(0.01))
        assertTrue(host.isAngleInRange(90.0))
        assertFalse(host.isRibValid(0))
    }

    @Test
    fun `stats max wind area and top entry`() {
        val out = host.assessAll(listOf(
            FormParams(2.0, 5, 45.0),
            FormParams(1.5, 3, 60.0),
        ))
        assertTrue(stats.maxWindArea(out) > 0.0)
        assertNotNull(stats.topWindArea(out))
    }

    @Test
    fun `message of rib code`() {
        assertEquals("骨数非法", stats.messageOf(FORM_CODE_RIB))
    }
}
