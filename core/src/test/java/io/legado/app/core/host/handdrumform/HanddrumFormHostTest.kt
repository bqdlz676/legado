package io.legado.app.core.host.handdrumform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/**
 * 形制宿主测试：正例、边界（0/1/极大/NaN）、非法入参、幂等、空态、降级归属逐类覆盖。
 * 断言给具体数值，不用占位断言；时间入参取固定长整数，不依赖系统钟。
 */
class HanddrumFormHostTest {

    private val nowMs = 1_733_680_000_000L

    private fun host() = HanddrumFormHost()

    @Test
    fun `正例蒙皮面积为正且有限`() {
        val state = host().compute(HanddrumFormSpec(180.0, 240.0, 360.0, 1800.0), nowMs)
        assertTrue(state is HanddrumFormState.Ready)
        val result = (state as HanddrumFormState.Ready).result
        assertTrue(result.skinAreaMm2 > 0.0)
        assertTrue(result.skinAreaMm2.isFinite())
    }

    @Test
    fun `正例鼓腔容积为正`() {
        val state = host().compute(HanddrumFormSpec(180.0, 240.0, 360.0, 1800.0), nowMs)
        val result = (state as HanddrumFormState.Ready).result
        assertTrue(result.cavityVolumeMm3 > 0.0)
    }

    @Test
    fun `单位张力等于绷力除以单侧鼓面面积`() {
        val faceD = 240.0
        val force = 1800.0
        val state = host().compute(HanddrumFormSpec(180.0, faceD, 360.0, force), nowMs)
        val result = (state as HanddrumFormState.Ready).result
        val expected = force / (PI * (faceD / 2.0) * (faceD / 2.0))
        assertEquals(expected, result.faceUnitTensionNPerMm2, 1e-9)
    }

    @Test
    fun `蒙皮面积计入两张鼓面`() {
        val faceD = 240.0
        val state = host().compute(HanddrumFormSpec(180.0, faceD, 360.0, 1800.0), nowMs)
        val result = (state as HanddrumFormState.Ready).result
        val twoFaces = 2.0 * PI * (faceD / 2.0) * (faceD / 2.0)
        assertTrue(result.skinAreaMm2 > twoFaces)
    }

    @Test
    fun `空规格落 Failed 空输入码`() {
        val state = host().compute(HanddrumFormSpec.EMPTY, nowMs)
        assertTrue(state is HanddrumFormState.Failed)
        assertEquals(FormErrorCode.EMPTY_INPUT, (state as HanddrumFormState.Failed).code)
    }

    @Test
    fun `单量 NaN 落非有限码`() {
        val state = host().compute(HanddrumFormSpec(Double.NaN, 240.0, 360.0, 1800.0), nowMs)
        assertEquals(FormErrorCode.NOT_FINITE, (state as HanddrumFormState.Failed).code)
    }

    @Test
    fun `负直径落非正数码`() {
        val state = host().compute(HanddrumFormSpec(-180.0, 240.0, 360.0, 1800.0), nowMs)
        assertEquals(FormErrorCode.NON_POSITIVE, (state as HanddrumFormState.Failed).code)
    }

    @Test
    fun `超上限落越界码`() {
        val state = host().compute(HanddrumFormSpec(180.0, 240.0, 20000.0, 1800.0), nowMs)
        assertEquals(FormErrorCode.OVER_LIMIT, (state as HanddrumFormState.Failed).code)
    }

    @Test
    fun `腰径不小于面径落比例错误码`() {
        val state = host().compute(HanddrumFormSpec(240.0, 200.0, 360.0, 1800.0), nowMs)
        assertEquals(FormErrorCode.BAD_RATIO, (state as HanddrumFormState.Failed).code)
    }

    @Test
    fun `零长度落非正数码`() {
        val state = host().compute(HanddrumFormSpec(180.0, 240.0, 0.0, 1800.0), nowMs)
        assertEquals(FormErrorCode.NON_POSITIVE, (state as HanddrumFormState.Failed).code)
    }

    @Test
    fun `同一规格两次计算结果一致幂等`() {
        val h = host()
        val spec = HanddrumFormSpec(170.0, 230.0, 350.0, 1600.0)
        val first = (h.compute(spec, nowMs) as HanddrumFormState.Ready).result
        val second = (h.compute(spec, nowMs) as HanddrumFormState.Ready).result
        assertEquals(first.skinAreaMm2, second.skinAreaMm2, 1e-12)
        assertEquals(first.cavityVolumeMm3, second.cavityVolumeMm3, 1e-12)
        assertEquals(first.faceUnitTensionNPerMm2, second.faceUnitTensionNPerMm2, 1e-12)
    }

    @Test
    fun `腰径近面径落 Degraded`() {
        val state = host().compute(HanddrumFormSpec(230.0, 240.0, 360.0, 1800.0), nowMs)
        assertTrue(state is HanddrumFormState.Degraded)
    }

    @Test
    fun `接近上限的合法值结果有限`() {
        val state = host().compute(HanddrumFormSpec(9000.0, 9999.0, 5000.0, 50000.0), nowMs)
        assertTrue(state is HanddrumFormState.Ready)
        val result = (state as HanddrumFormState.Ready).result
        assertTrue(result.skinAreaMm2.isFinite())
        assertTrue(result.cavityVolumeMm3.isFinite())
    }

    @Test
    fun `极小正直径不触发除零`() {
        val state = host().compute(HanddrumFormSpec(0.8, 1.0, 2.0, 10.0), nowMs)
        assertTrue(state is HanddrumFormState.Ready)
        val result = (state as HanddrumFormState.Ready).result
        assertTrue(result.faceUnitTensionNPerMm2.isFinite())
        assertTrue(result.faceUnitTensionNPerMm2 > 0.0)
    }

    @Test
    fun `初始统计为空态`() {
        val stats = host().snapshot()
        assertEquals(HanddrumFormStats.Empty, stats)
    }

    @Test
    fun `非法入参累加拒绝计数`() {
        val h = host()
        h.compute(HanddrumFormSpec(-1.0, 240.0, 360.0, 1800.0), nowMs)
        assertEquals(1, h.snapshot().rejected)
        assertEquals(0, h.snapshot().accepted)
    }

    // 对账 · 常备档共三型，标签与预览规格条数一致。
    @Test
    fun `preset catalog count labels and specs agree`() {
        val h = host()
        assertEquals(3, h.presetCount())
        assertEquals(3, h.presetLabels().size)
        assertTrue(h.presetLabels().contains("大号腰鼓"))
        assertEquals(3, h.presetSpecs().size)
    }

    // 对账 · 拆解两段之和平衡；大面积结果比较值为正。
    @Test
    fun `breakdown balanced and area comparison signed`() {
        val h = host()
        val medium = (h.compute(HanddrumFormSpec(180.0, 240.0, 360.0, 1800.0), nowMs)
            as HanddrumFormState.Ready).result
        val large = (h.compute(HanddrumFormSpec(240.0, 300.0, 480.0, 2200.0), nowMs)
            as HanddrumFormState.Ready).result
        assertTrue(h.auditBreakdown(medium))
        assertTrue(h.compareArea(large, medium) > 0.0)
    }
}
