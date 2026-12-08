package io.legado.app.core.host.bellform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * bellform 形制判定测试：覆盖正常分档、边界 0/1/极大/NaN、非法入参、幂等与空态。
 * 断言口径：非法入参只校验错误码与非空对象，不允许依赖异常分支。
 */
class BellformHostTest {

    private val host = BellformHost()

    @Test
    fun 深腹钟形按腹深口径比落档() {
        val result = host.inspect(60.0, 60.0, 20.0)
        assertEquals(FormClass.DEEP_BELLY, result.formClass)
        assertEquals(FormError.OK, result.error)
    }

    @Test
    fun 侈口宽腹落在中间比值档() {
        val result = host.inspect(60.0, 45.0, 20.0)
        assertEquals(FormClass.WIDE_MOUTH, result.formClass)
    }

    @Test
    fun 浅腹盆形落在低比值档() {
        val result = host.inspect(60.0, 30.0, 15.0)
        assertEquals(FormClass.SHALLOW_BELLY, result.formClass)
    }

    @Test
    fun 高足鬲形由足高腹深比触发() {
        val result = host.inspect(60.0, 40.0, 36.0)
        assertEquals(FormClass.TALL_LEG, result.formClass)
    }

    @Test
    fun 腹深口径比按原值相除() {
        val result = host.inspect(60.0, 30.0, 15.0)
        assertEquals(0.5, result.bellyToRim, 1e-9)
    }

    @Test
    fun 对称性归一在零到一之间() {
        val result = host.inspect(60.0, 40.0, 20.0)
        assertTrue(result.symmetry >= 0.0 && result.symmetry <= 1.0)
    }

    @Test
    fun 零腹深返回错误码不抛异常() {
        val result = host.inspect(60.0, 0.0, 20.0)
        assertEquals(FormError.NON_POSITIVE, result.error)
        assertTrue(result.note.isNotEmpty())
    }

    @Test
    fun 负尺寸归入非正错误码() {
        val result = host.inspect(60.0, -10.0, 20.0)
        assertEquals(FormError.NON_POSITIVE, result.error)
    }

    @Test
    fun `NaN 入参归入缺测错误码`() {
        val result = host.inspect(Double.NaN, 40.0, 20.0)
        assertEquals(FormError.NAN_INPUT, result.error)
    }

    @Test
    fun 超量程极大值归入越界错误码() {
        val result = host.inspect(20000.0, 40.0, 20.0)
        assertEquals(FormError.OUT_OF_RANGE, result.error)
    }

    @Test
    fun 低于下限极小口沿归入过窄错误码() {
        val result = host.inspect(0.5, 40.0, 20.0)
        assertEquals(FormError.RIM_TOO_NARROW, result.error)
    }

    @Test
    fun 足高不足归入过短错误码() {
        val result = host.inspect(60.0, 40.0, 0.5)
        assertEquals(FormError.LEG_TOO_SHORT, result.error)
    }

    @Test
    fun 全零采样归入空采样错误码() {
        val result = host.inspect(0.0, 0.0, 0.0)
        assertEquals(FormError.EMPTY_SAMPLE, result.error)
    }

    @Test
    fun 单值重复采样返回确定对象() {
        val first = host.inspect(60.0, 60.0, 60.0)
        assertTrue(first.sample.rimDiameter == 60.0)
        assertTrue(first.sample.bellyDepth == 60.0)
        assertTrue(first.sample.legHeight == 60.0)
    }

    @Test
    fun 同一入参两次判定幂等相等() {
        val first = host.inspect(60.0, 45.0, 20.0)
        val second = host.inspect(60.0, 45.0, 20.0)
        assertEquals(first.formClass, second.formClass)
        assertEquals(first.bellyToRim, second.bellyToRim, 1e-9)
    }

    @Test
    fun 非法入参链路不抛异常() {
        val candidates = listOf(
            host.inspect(Double.NaN, -3.0, 0.0),
            host.inspect(200000.0, 1.0, 1.0),
            host.inspect(0.2, 0.2, 0.2)
        )
        assertTrue(candidates.all { it.error != FormError.OK })
    }

    @Test
    fun 腹深超口径比例归入过深错误码() {
        val result = host.inspect(60.0, 140.0, 20.0)
        assertEquals(FormError.BELLY_TOO_DEEP, result.error)
    }

    @Test
    fun 汇总计数区分有效与非法样本() {
        val stats = BellformStats().tally(
            listOf(
                host.inspect(60.0, 60.0, 20.0),
                host.inspect(0.0, 0.0, 0.0)
            )
        )
        assertEquals(2, stats.total)
        assertEquals(1, stats.valid)
        assertEquals(1, stats.invalidCount)
    }

    @Test
    fun `ratio deep gate equal edge stays deep belly`() {
        val r = host.inspect(60.0, 54.0, 20.0)
        assertEquals(0.90, r.bellyToRim, 1e-9)
        assertEquals(FormClass.DEEP_BELLY, r.formClass)
    }

    @Test
    fun `leg tall gate equal edge stays tall leg`() {
        val r = host.inspect(60.0, 40.0, 32.0)
        assertEquals(0.80, r.legToBelly, 1e-9)
        assertEquals(FormClass.TALL_LEG, r.formClass)
    }

    @Test
    fun `belly two point two times rim does not trip deep error`() {
        val r = host.inspect(60.0, 132.0, 20.0)
        assertEquals(FormError.OK, r.error)
    }

    @Test
    fun `plausible flags ok only and compare prefers valid`() {
        val ok = host.inspect(60.0, 60.0, 20.0)
        val bad = host.inspect(0.0, 0.0, 0.0)
        assertTrue(host.isPlausible(ok))
        assertTrue(!host.isPlausible(bad))
        assertTrue(host.compare(ok, bad) > 0)
    }
}
