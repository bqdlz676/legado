package io.legado.app.core.host.rodcaseblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 兜底包测试：六种入参各返回确定对象，覆盖正常、边界、非法、幂等、空态。 */
class RodcaseblankHostTest {

    private val host = RodcaseblankHost()

    private fun resolve(
        rods: List<Double> = listOf(1.0, 2.0),
        diameter: Double = 1.5,
        digits: Int = 3,
        length: Double = 120.0
    ) = host.resolve(BlankInput(rods, diameter, digits, length))

    @Test
    fun `空筹归入空筹类别且用筹记零`() {
        val r = resolve(rods = emptyList())
        assertEquals(BlankKind.EMPTY_RODS, r.kind)
        assertEquals(0, r.rodCount)
    }

    @Test
    fun `零筹径归入零径类别并夹到下限`() {
        val r = resolve(diameter = 0.0)
        assertEquals(BlankKind.ZERO_DIAMETER, r.kind)
        assertEquals(BlankLimits.MIN_DIAMETER_MM, r.diameterMm, 1e-12)
    }

    @Test
    fun `负位数归入负位类别并夹到一位`() {
        val r = resolve(digits = -4)
        assertEquals(BlankKind.NEG_DIGITS, r.kind)
        assertEquals(BlankLimits.MIN_DIGITS, r.digits)
    }

    @Test
    fun `全 NaN 归入全 NaN 类别且回下限默认`() {
        val r = resolve(diameter = Double.NaN, length = Double.NaN)
        assertEquals(BlankKind.ALL_NAN, r.kind)
        assertTrue(r.diameterMm.isFinite())
        assertTrue(r.lengthMm.isFinite())
        assertEquals(BlankLimits.MIN_DIAMETER_MM, r.diameterMm, 1e-12)
    }

    @Test
    fun `极巨筹径归入超上限类别并夹到上限`() {
        val r = resolve(diameter = 99.0)
        assertEquals(BlankKind.OVERFLOW, r.kind)
        assertEquals(BlankLimits.MAX_DIAMETER_MM, r.diameterMm, 1e-12)
    }

    @Test
    fun `极微筹长归入低于下限类别并夹到下限`() {
        val r = resolve(length = 1.0)
        assertEquals(BlankKind.UNDERFLOW, r.kind)
        assertEquals(BlankLimits.MIN_LENGTH_MM, r.lengthMm, 1e-12)
    }

    @Test
    fun `六种兜底结果字段均非空确定`() {
        val results = listOf(
            host.emptyRods(),
            host.zeroDiameter(),
            host.negativeDigits(),
            host.allNaN(),
            host.overflow(5),
            host.underflow(5)
        )
        results.forEach {
            assertNotNull(it.fallbackNote)
            assertTrue(it.diameterMm.isFinite())
            assertTrue(it.lengthMm.isFinite())
        }
    }

    @Test
    fun `同一入参两次兜底结果一致幂等`() {
        val first = resolve(diameter = 99.0)
        val second = resolve(diameter = 99.0)
        assertEquals(first, second)
    }

    @Test
    fun `兜底注记非空说明触发原因`() {
        host.emptyRods().fallbackNote.let { assertTrue(it.isNotEmpty()) }
        host.allNaN().fallbackNote.let { assertTrue(it.isNotEmpty()) }
    }

    @Test
    fun `类别码与枚举一一对应`() {
        assertEquals(BlankKind.EMPTY_RODS.code, host.emptyRods().code)
        assertEquals(BlankKind.OVERFLOW.code, host.overflow(1).code)
        assertEquals(BlankKind.UNDERFLOW.code, host.underflow(1).code)
    }

    @Test
    fun `入口分派空筹`() {
        assertEquals(BlankKind.EMPTY_RODS, resolve(rods = emptyList()).kind)
    }

    @Test
    fun `入口分派零筹径`() {
        assertEquals(BlankKind.ZERO_DIAMETER, resolve(diameter = 0.0).kind)
    }

    @Test
    fun `入口分派全 NaN`() {
        assertEquals(BlankKind.ALL_NAN, resolve(length = Double.NaN).kind)
    }

    @Test
    fun `入口分派极巨筹长`() {
        assertEquals(BlankKind.OVERFLOW, resolve(length = 999.0).kind)
    }

    @Test
    fun `入口分派极微筹径`() {
        assertEquals(BlankKind.UNDERFLOW, resolve(diameter = 0.01).kind)
    }

    @Test
    fun `合法入参原样折算不触发兜底`() {
        val r = resolve()
        assertEquals(BlankKind.NORMAL, r.kind)
        assertEquals(1.5, r.diameterMm, 1e-12)
        assertEquals(3, r.digits)
        assertEquals(2, r.rodCount)
    }

    @Test
    fun `清单内含 NaN 元素不影响正常分派`() {
        val r = resolve(rods = listOf(Double.NaN, 3.0))
        assertEquals(BlankKind.NORMAL, r.kind)
        assertEquals(2, r.rodCount)
    }

    @Test
    fun `极巨位数夹到三十六`() {
        val r = resolve(digits = 80)
        assertEquals(BlankKind.OVERFLOW, r.kind)
        assertEquals(BlankLimits.MAX_DIGITS, r.digits)
    }

    @Test
    fun `六种工厂结果均标记确定性`() {
        listOf(
            host.emptyRods(),
            host.zeroDiameter(),
            host.negativeDigits(),
            host.allNaN(),
            host.overflow(2),
            host.underflow(2)
        ).forEach { assertTrue(it.deterministic) }
    }

    @Test
    fun `夹档函数落在上下限之间`() {
        assertEquals(BlankLimits.MIN_LENGTH_MM, host.clampLength(1.0), 1e-12)
        assertEquals(BlankLimits.MAX_DIAMETER_MM, host.clampDiameter(99.0), 1e-12)
    }

    @Test
    fun `lower bound endpoints resolve as normal`() {
        val r = host.resolve(
            BlankInput(listOf(1.0), BlankLimits.MIN_DIAMETER_MM, BlankLimits.MIN_DIGITS, BlankLimits.MIN_LENGTH_MM)
        )
        assertEquals(BlankKind.NORMAL, r.kind)
        assertEquals(BlankLimits.MIN_DIAMETER_MM, r.diameterMm, 1e-12)
        assertEquals(BlankLimits.MIN_DIGITS, r.digits)
        assertEquals(BlankLimits.MIN_LENGTH_MM, r.lengthMm, 1e-12)
        assertEquals(1, r.rodCount)
    }

    @Test
    fun `upper bound endpoints resolve as normal`() {
        val r = host.resolve(
            BlankInput(listOf(1.0), BlankLimits.MAX_DIAMETER_MM, BlankLimits.MAX_DIGITS, BlankLimits.MAX_LENGTH_MM)
        )
        assertEquals(BlankKind.NORMAL, r.kind)
        assertEquals(BlankLimits.MAX_DIAMETER_MM, r.diameterMm, 1e-12)
        assertEquals(BlankLimits.MAX_DIGITS, r.digits)
        assertEquals(BlankLimits.MAX_LENGTH_MM, r.lengthMm, 1e-12)
    }
}
