package io.legado.app.core.host.maskfaceform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

// 面具形态测算主机测试：覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等与空态。

class MaskfaceFormHostTest {

    private val host = MaskfaceFormHost()

    @Test
    fun `正常面具三项比值按口径算出`() {
        val result = host.evaluate(MaskfaceFormSpec(30.0, 20.0, 8.0, 5, 45.0))
        assertTrue(result.isValid)
        assertEquals(0.4, result.coverageRatio, 1e-9)
        assertEquals(8.0 / 30.0, result.eyeRatio, 1e-9)
        assertEquals(5, result.freedom)
        assertEquals(1.5, result.rodRatio, 1e-9)
    }

    @Test
    fun `覆盖比等于眼孔距除以面宽`() {
        val result = host.evaluate(MaskfaceFormSpec(20.0, 10.0, 4.0, 2, 20.0))
        assertEquals(0.4, result.coverageRatio, 1e-9)
    }

    @Test
    fun `眼孔位比等于眼孔距除以面高`() {
        val result = host.evaluate(MaskfaceFormSpec(20.0, 10.0, 4.0, 2, 20.0))
        assertEquals(0.2, result.eyeRatio, 1e-9)
    }

    @Test
    fun `自由度超出档位上限截断到十二`() {
        val result = host.evaluate(MaskfaceFormSpec(30.0, 20.0, 8.0, 99, 30.0))
        assertEquals(MaskfaceFormAnchor.MAX_FREEDOM, result.freedom)
    }

    @Test
    fun `自由度在档位内原样保留`() {
        val result = host.evaluate(MaskfaceFormSpec(30.0, 20.0, 8.0, 7, 30.0))
        assertEquals(7, result.freedom)
    }

    @Test
    fun `杆长配比等于杆长除以面高`() {
        val result = host.evaluate(MaskfaceFormSpec(24.0, 16.0, 6.0, 3, 36.0))
        assertEquals(1.5, result.rodRatio, 1e-9)
    }

    @Test
    fun `面高为零判尺寸非法`() {
        val result = host.evaluate(MaskfaceFormSpec(0.0, 20.0, 8.0, 3, 30.0))
        assertEquals(MaskfaceFormCode.INVALID_SIZE, result.errorCode)
        assertFalse(result.isValid)
    }

    @Test
    fun `面宽为负判尺寸非法`() {
        val result = host.evaluate(MaskfaceFormSpec(30.0, -1.0, 8.0, 3, 30.0))
        assertEquals(MaskfaceFormCode.INVALID_SIZE, result.errorCode)
    }

    @Test
    fun `眼孔距为负判眼孔非法`() {
        val result = host.evaluate(MaskfaceFormSpec(30.0, 20.0, -1.0, 3, 30.0))
        assertEquals(MaskfaceFormCode.BAD_EYE_SPACING, result.errorCode)
    }

    @Test
    fun `眼孔距大于面宽判眼孔非法`() {
        val result = host.evaluate(MaskfaceFormSpec(30.0, 20.0, 25.0, 3, 30.0))
        assertEquals(MaskfaceFormCode.BAD_EYE_SPACING, result.errorCode)
    }

    @Test
    fun `关节数为负判关节非法`() {
        val result = host.evaluate(MaskfaceFormSpec(30.0, 20.0, 8.0, -1, 30.0))
        assertEquals(MaskfaceFormCode.BAD_JOINT, result.errorCode)
    }

    @Test
    fun `杆长为负判杆长非法`() {
        val result = host.evaluate(MaskfaceFormSpec(30.0, 20.0, 8.0, 3, -5.0))
        assertEquals(MaskfaceFormCode.BAD_ROD, result.errorCode)
    }

    @Test
    fun `面高为 NaN 判非有限值`() {
        val result = host.evaluate(MaskfaceFormSpec(Double.NaN, 20.0, 8.0, 3, 30.0))
        assertEquals(MaskfaceFormCode.NOT_FINITE, result.errorCode)
    }

    @Test
    fun `杆长为无穷判非有限值`() {
        val result = host.evaluate(MaskfaceFormSpec(30.0, 20.0, 8.0, 3, Double.POSITIVE_INFINITY))
        assertEquals(MaskfaceFormCode.NOT_FINITE, result.errorCode)
    }

    @Test
    fun `尺寸超过极巨上限判极巨`() {
        val result = host.evaluate(MaskfaceFormSpec(2.0e7, 20.0, 8.0, 3, 30.0))
        assertEquals(MaskfaceFormCode.TOO_VAST, result.errorCode)
    }

    @Test
    fun `尺寸低于极微下限判极微`() {
        val result = host.evaluate(MaskfaceFormSpec(1.0e-9, 20.0, 8.0, 3, 30.0))
        assertEquals(MaskfaceFormCode.TOO_TINY, result.errorCode)
    }

    @Test
    fun `同一入参重复测算结果一致`() {
        val spec = MaskfaceFormSpec(30.0, 20.0, 8.0, 5, 45.0)
        val first = host.evaluate(spec)
        val second = host.evaluate(spec)
        assertEquals(first, second)
    }

    @Test
    fun `空清单批量测算返回空列表`() {
        val results = host.evaluateAll(emptyList())
        assertTrue(results.isEmpty())
    }

    @Test
    fun `眼孔距偏宽注记傩戏偏窄注记影戏`() {
        val nuo = host.evaluate(MaskfaceFormSpec(30.0, 20.0, 12.0, 3, 30.0))
        val shadow = host.evaluate(MaskfaceFormSpec(30.0, 20.0, 6.0, 3, 30.0))
        assertEquals(MaskfaceFormAnchor.NOTE_NUO, nuo.note)
        assertEquals(MaskfaceFormAnchor.NOTE_SHADOW, shadow.note)
    }

    @Test
    fun `失败结果字段完整且比值占位为零`() {
        val result = host.evaluate(MaskfaceFormSpec(-1.0, 20.0, 8.0, 3, 30.0))
        assertNotNull(result)
        assertEquals(0.0, result.coverageRatio, 1e-9)
        assertEquals(0, result.freedom)
    }

    @Test
    fun `audit marks each validation branch`() {
        val ok = host.audit(MaskfaceFormSpec(30.0, 20.0, 8.0, 5, 45.0))
        assertTrue(ok.allOk)
        val badJoint = host.audit(MaskfaceFormSpec(30.0, 20.0, 8.0, -1, 30.0))
        assertFalse(badJoint.jointOk)
        assertFalse(badJoint.allOk)
    }

    @Test
    fun `split valid separates valid and invalid`() {
        val results = host.evaluateAll(
            listOf(
                MaskfaceFormSpec(30.0, 20.0, 8.0, 5, 45.0),
                MaskfaceFormSpec(0.0, 20.0, 8.0, 3, 30.0)
            )
        )
        val (valid, invalid) = host.splitValid(results)
        assertEquals(1, valid.size)
        assertEquals(1, invalid.size)
    }

    @Test
    fun `empty batch summary all zero`() {
        val summary = MaskfaceFormStatsCalculator().summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0, summary.validCount)
        assertEquals(0.0, summary.avgCoverageRatio, 1e-9)
    }

    @Test
    fun `coverage and rod labels map to bands`() {
        assertEquals("窄", MaskfaceFormLevel.coverageLabel(0.1))
        assertEquals("适中", MaskfaceFormLevel.coverageLabel(0.4))
        assertEquals("宽", MaskfaceFormLevel.coverageLabel(0.7))
        assertEquals("短", MaskfaceFormLevel.rodLabel(0.5))
        assertEquals("等称", MaskfaceFormLevel.rodLabel(1.1))
        assertEquals("长", MaskfaceFormLevel.rodLabel(1.6))
    }

    @Test
    fun `eye spacing equal to width stays valid`() {
        val result = host.evaluate(MaskfaceFormSpec(30.0, 20.0, 20.0, 3, 30.0))
        assertTrue(result.isValid)
    }
}
