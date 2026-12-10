package io.legado.app.core.host.steamerbasketform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 形制包测试：覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等、空态与状态迁移。

class SteamerbasketformHostTest {

    private val host = SteamerbasketformHost()

    // 正常入参：三项指标均为正，层数与入参一致。
    @Test
    fun `正常入参三项指标为正`() {
        val r = host.compute(FormInput(28.0, 5.0, 2))
        assertTrue(r is FormResult.Ready)
        val ready = r as FormResult.Ready
        assertTrue(ready.volumePerLayer > 0.0)
        assertTrue(ready.bambooTotal > 0.0)
        assertTrue(ready.steamFlux > 0.0)
        assertEquals(2, ready.layers)
    }

    // 单层容积按圆柱公式 π·(d/2)²·h 回算，允许浮点误差。
    @Test
    fun `容积按圆柱公式回算`() {
        val r = host.compute(FormInput(20.0, 4.0, 1))
        val ready = r as FormResult.Ready
        val expect = Math.PI * 10.0 * 10.0 * 4.0
        assertEquals(expect, ready.volumePerLayer, 1e-6)
    }

    // 需篾总长随层数增加：同径同高下两层篾长应大于一层。
    @Test
    fun `篾长随层数增加`() {
        val one = host.compute(FormInput(28.0, 5.0, 1)) as FormResult.Ready
        val two = host.compute(FormInput(28.0, 5.0, 2)) as FormResult.Ready
        assertTrue(two.bambooTotal > one.bambooTotal)
    }

    // 蒸汽通量随层数分摊递减：两层通量应小于一层。
    @Test
    fun `通量随层数递减`() {
        val one = host.compute(FormInput(28.0, 5.0, 1)) as FormResult.Ready
        val two = host.compute(FormInput(28.0, 5.0, 2)) as FormResult.Ready
        assertTrue(two.steamFlux < one.steamFlux)
    }

    // 零笼高：归笼高越界，返回 Invalid 而非抛异常。
    @Test
    fun `零笼高判非法`() {
        val r = host.compute(FormInput(28.0, 0.0, 2))
        assertTrue(r is FormResult.Invalid)
        assertEquals(FormErrorCode.HEIGHT_OUT_OF_RANGE, (r as FormResult.Invalid).errorCode)
    }

    // 零笼径：归笼径越界。
    @Test
    fun `零笼径判非法`() {
        val r = host.compute(FormInput(0.0, 5.0, 2))
        assertEquals(FormErrorCode.DIAMETER_OUT_OF_RANGE, (r as FormResult.Invalid).errorCode)
    }

    // 负笼径：归笼径越界。
    @Test
    fun `负笼径判非法`() {
        val r = host.compute(FormInput(-6.0, 5.0, 2))
        assertEquals(FormErrorCode.DIAMETER_OUT_OF_RANGE, (r as FormResult.Invalid).errorCode)
    }

    // 笼径 NaN：先于范围判断，记非数值错。
    @Test
    fun `笼径 NaN 判非数值`() {
        val r = host.compute(FormInput(Double.NaN, 5.0, 2))
        assertEquals(FormErrorCode.DIAMETER_NOT_A_NUMBER, (r as FormResult.Invalid).errorCode)
    }

    // 笼高 NaN：记笼高非数值错。
    @Test
    fun `笼高 NaN 判非数值`() {
        val r = host.compute(FormInput(28.0, Double.NaN, 2))
        assertEquals(FormErrorCode.HEIGHT_NOT_A_NUMBER, (r as FormResult.Invalid).errorCode)
    }

    // 圈数为零：记圈数非法，不触发除零。
    @Test
    fun `零圈数判非法且不抛异常`() {
        val r = host.compute(FormInput(28.0, 5.0, 0))
        assertEquals(FormErrorCode.LAYERS_NOT_A_NUMBER, (r as FormResult.Invalid).errorCode)
    }

    // 圈数超上限：记圈数越界。
    @Test
    fun `圈数超上限判非法`() {
        val r = host.compute(FormInput(28.0, 5.0, 21))
        assertEquals(FormErrorCode.LAYERS_OUT_OF_RANGE, (r as FormResult.Invalid).errorCode)
    }

    // 极巨笼径（超上限）：判越界。
    @Test
    fun `极巨笼径判非法`() {
        val r = host.compute(FormInput(200.0, 5.0, 2))
        assertEquals(FormErrorCode.DIAMETER_OUT_OF_RANGE, (r as FormResult.Invalid).errorCode)
    }

    // 极微笼径（低于下限）：判越界。
    @Test
    fun `极微笼径判非法`() {
        val r = host.compute(FormInput(0.05, 5.0, 2))
        assertEquals(FormErrorCode.DIAMETER_OUT_OF_RANGE, (r as FormResult.Invalid).errorCode)
    }

    // 幂等：同一入参连算两次，结果字段逐字相等。
    @Test
    fun `同一入参两次结果一致`() {
        val a = host.compute(FormInput(28.0, 5.0, 2))
        val b = host.compute(FormInput(28.0, 5.0, 2))
        assertEquals(a, b)
    }

    // 边界一层：圈数取下限应通过校验。
    @Test
    fun `圈数下限一层通过`() {
        val r = host.compute(FormInput(28.0, 5.0, 1))
        assertTrue(r is FormResult.Ready)
    }

    // 事件驱动：合法入参迁移到 Resolved，Reset 回到 Idle。
    @Test
    fun `事件迁移 Resolved 后复位 Idle`() {
        val s1 = host.handle(FormHostEvent.ComputeRequested(FormInput(28.0, 5.0, 2), 1000L))
        assertTrue(s1 is FormState.Resolved)
        val s2 = host.handle(FormHostEvent.Reset)
        assertTrue(s2 is FormState.Idle)
    }

    // 统计累计：一条有效一条非法，计数与错误码分别落位。
    @Test
    fun `统计累计有效与非法`() {
        val acc = FormStatsAccumulator()
        acc.record(host.compute(FormInput(28.0, 5.0, 2)))
        acc.record(host.compute(FormInput(-1.0, 5.0, 2)))
        val snap = acc.snapshot()
        assertEquals(1, snap.readyCount)
        assertEquals(1, snap.invalidCount)
        assertEquals("E-D-RANGE", snap.lastErrorCode)
    }

    // 非法结果原因文字非空，原始入参随结果回显。
    @Test
    fun `非法结果带回原因与原始入参`() {
        val r = host.compute(FormInput(0.0, 0.0, 0)) as FormResult.Invalid
        assertTrue(r.reason.isNotEmpty())
        assertEquals(0.0, r.raw.diameterCm, 0.0)
    }

    // 主路径：笼径 1.0、笼高 0.1、层数 1 压在下限等号，通过校验落 Ready。
    @Test
    fun `lower bound equal inputs pass validation`() {
        val r = host.compute(FormInput(1.0, 0.1, 1))
        assertTrue(r is FormResult.Ready)
        val ready = r as FormResult.Ready
        assertEquals(1.0, ready.diameterCm, 1e-9)
        assertEquals(0.1, ready.heightCm, 1e-9)
        assertEquals(1, ready.layers)
    }

    // 边界：笼径 120.0、笼高 60.0、层数 20 压在上限等号，通过校验落 Ready。
    @Test
    fun `upper bound equal inputs pass validation`() {
        val r = host.compute(FormInput(120.0, 60.0, 20))
        assertTrue(r is FormResult.Ready)
        val ready = r as FormResult.Ready
        assertEquals(120.0, ready.diameterCm, 1e-9)
        assertEquals(60.0, ready.heightCm, 1e-9)
        assertEquals(20, ready.layers)
    }
}
