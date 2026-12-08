package io.legado.app.core.nightdim

import io.legado.app.core.nightdim.tone.ToneClamp
import io.legado.app.core.nightdim.tone.ToneCurve
import io.legado.app.core.nightdim.tone.ToneCurveBuilder
import io.legado.app.core.nightdim.tone.TonePreset
import io.legado.app.core.nightdim.tone.TonePresetMap
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * tone 子包验收：插值端点、越界夹紧、色温不受亮度夹紧影响、预设值。
 */
class ToneCurveBuilderTest {

    private val base = ToneCurve(82, 40, 60)

    @Test
    fun `progress 为 1 时返回基础曲线三个通道`() {
        val curve = ToneCurveBuilder.build(1f, base)
        assertEquals(82, curve.brightness)
        assertEquals(40, curve.warmth)
        assertEquals(60, curve.contrast)
    }

    @Test
    fun `progress 为 0 时落到最暗档亮度 12 并叠加暖色与对比增量`() {
        val curve = ToneCurveBuilder.build(0f, base)
        assertEquals(12, curve.brightness)
        assertEquals(65, curve.warmth)
        assertEquals(70, curve.contrast)
    }

    @Test
    fun `progress 中点亮度为两端线性均值`() {
        val curve = ToneCurveBuilder.build(0.5f, base)
        assertEquals(47, curve.brightness)
    }

    @Test
    fun `progress 越界向下夹紧到最暗档`() {
        val curve = ToneCurveBuilder.build(-0.2f, base)
        assertEquals(12, curve.brightness)
    }

    @Test
    fun `progress 越界向上夹紧到基础曲线`() {
        val curve = ToneCurveBuilder.build(1.3f, base)
        assertEquals(82, curve.brightness)
    }

    @Test
    fun `亮度下限保护把过低亮度抬到 min 但色温原样保留`() {
        val low = ToneCurve(3, 70, 55)
        val clamped = ToneClamp.apply(low, min = 8, max = 100)
        assertEquals(8, clamped.brightness)
        assertEquals(70, clamped.warmth)
        assertEquals(55, clamped.contrast)
    }

    @Test
    fun `亮度上限保护把过高亮度压到 max`() {
        val high = ToneCurve(96, 30, 60)
        val clamped = ToneClamp.apply(high, min = 8, max = 90)
        assertEquals(90, clamped.brightness)
        assertEquals(30, clamped.warmth)
    }

    @Test
    fun `构造曲线时越界字段被夹紧到 0 到 100`() {
        val dirty = ToneCurve(120, -9, 60)
        assertEquals(100, dirty.brightness)
        assertEquals(0, dirty.warmth)
    }

    @Test
    fun `四个预设曲线数值与映射表一致`() {
        assertEquals(ToneCurve(82, 40, 60), TonePresetMap.toCurve(TonePreset.PAPER))
        assertEquals(ToneCurve(45, 30, 78), TonePresetMap.toCurve(TonePreset.INK))
        assertEquals(ToneCurve(20, 70, 55), TonePresetMap.toCurve(TonePreset.NIGHT))
        assertEquals(ToneCurve(100, 25, 68), TonePresetMap.toCurve(TonePreset.DAY))
    }
}
