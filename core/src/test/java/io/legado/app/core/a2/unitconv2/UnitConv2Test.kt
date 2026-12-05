package io.legado.app.core.a2.unitconv2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * unitconv2 四件（Model / UnitConvRules2 / UnitConvCore2 / UnitConv2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：长度 / 质量系数折换、温度摄氏仿射通路；双向同公式；
 * 半偶数进位；越界夹取；单位未收录、量纲互算、非有限输入判非法。
 */
class UnitConv2Test {

    /** 正例：1000 米 = 1 千米，PLAIN，长度族。 */
    @Test
    fun lengthMeterToKilometer() {
        val out = UnitConvCore2.convert(1000.0, "m", "km")
        assertEquals(1.0, out.result!!, 1e-12)
        assertEquals(Dim2.LENGTH, out.dim)
        assertEquals(ConvMark2.PLAIN, out.mark)
    }

    /** 正例：1 千米 = 1000 米，双向可逆。 */
    @Test
    fun lengthKilometerToMeter() {
        val out = UnitConvCore2.convert(1.0, "km", "m")
        assertEquals(1000.0, out.result!!, 1e-12)
        assertEquals(ConvMark2.PLAIN, out.mark)
    }

    /** 正例：150 厘米 = 1.5 米。 */
    @Test
    fun lengthCentimeterToMeter() {
        val out = UnitConvCore2.convert(150.0, "cm", "m")
        assertEquals(1.5, out.result!!, 1e-12)
        assertEquals(ConvMark2.PLAIN, out.mark)
    }

    /** 正例：1 英寸 = 2.54 厘米。 */
    @Test
    fun lengthInchToCentimeter() {
        val out = UnitConvCore2.convert(1.0, "in", "cm")
        assertEquals(2.54, out.result!!, 1e-12)
        assertEquals(ConvMark2.PLAIN, out.mark)
    }

    /** 正例：1 千克 = 1000 克，质量族。 */
    @Test
    fun massKilogramToGram() {
        val out = UnitConvCore2.convert(1.0, "kg", "g")
        assertEquals(1000.0, out.result!!, 1e-12)
        assertEquals(Dim2.MASS, out.dim)
        assertEquals(ConvMark2.PLAIN, out.mark)
    }

    /** 正例：2500 克 = 2.5 千克。 */
    @Test
    fun massGramToKilogram() {
        val out = UnitConvCore2.convert(2500.0, "g", "kg")
        assertEquals(2.5, out.result!!, 1e-12)
        assertEquals(ConvMark2.PLAIN, out.mark)
    }

    /** 正例：1 磅 ≈ 0.4536 千克（容差 1e-4）。 */
    @Test
    fun massPoundToKilogram() {
        val out = UnitConvCore2.convert(1.0, "lb", "kg")
        assertEquals(0.4536, out.result!!, 1e-4)
        assertEquals(ConvMark2.PLAIN, out.mark)
    }

    /** 正例：0 摄氏度 = 32 华氏度，温度族。 */
    @Test
    fun temperatureCelsiusToFahrenheit() {
        val out = UnitConvCore2.convert(0.0, "c", "f")
        assertEquals(32.0, out.result!!, 1e-12)
        assertEquals(Dim2.TEMPERATURE, out.dim)
        assertEquals(ConvMark2.PLAIN, out.mark)
    }

    /** 正例：32 华氏度 = 0 摄氏度，双向可逆。 */
    @Test
    fun temperatureFahrenheitToCelsius() {
        val out = UnitConvCore2.convert(32.0, "f", "c")
        assertEquals(0.0, out.result!!, 1e-12)
        assertEquals(ConvMark2.PLAIN, out.mark)
    }

    /** 正例：0 摄氏度 = 273.15 开尔文。 */
    @Test
    fun temperatureCelsiusToKelvin() {
        val out = UnitConvCore2.convert(0.0, "c", "k")
        assertEquals(273.15, out.result!!, 1e-12)
        assertEquals(ConvMark2.PLAIN, out.mark)
    }

    /** 边界：半偶数进位，2.5 → 2，3.5 → 4（小数位 0）；负小数位推定回默认档。 */
    @Test
    fun halfEvenRoundingToEven() {
        assertEquals(2.0, UnitConvCore2.convert(2.5, "m", "m", decimals = 0).result!!, 1e-12)
        assertEquals(4.0, UnitConvCore2.convert(3.5, "m", "m", decimals = 0).result!!, 1e-12)

        val assumed = UnitConvCore2.convert(1.0, "m", "m", decimals = -1)
        assertEquals(ConvMark2.ASSUMED, assumed.mark)
        assertEquals(1.0, assumed.result!!, 1e-12)
    }

    /** 边界：结果越界钳到 ±1e9，回执 CLAMPED 且留痕。 */
    @Test
    fun clampedOutOfRangeResult() {
        val out = UnitConvCore2.convert(2.0e12, "m", "km")
        assertEquals(UnitConvCore2.BOUND_RESULT, out.result!!, 1e6)
        assertEquals(ConvMark2.CLAMPED, out.mark)
        assertNotNull(out.issue)
    }

    /** 非法：目标单位未收录，INVALID，result 为 null。 */
    @Test
    fun invalidUnknownUnit() {
        val out = UnitConvCore2.convert(1.0, "m", "xyz")
        assertNull(out.result)
        assertNull(out.dim)
        assertEquals(ConvMark2.INVALID, out.mark)
        assertNotNull(out.issue)
    }

    /** 非法：长度与质量量纲互算判 INVALID；NaN 输入判 INVALID。 */
    @Test
    fun invalidMixedDimensionAndNonFinite() {
        val mixed = UnitConvCore2.convert(1.0, "m", "kg")
        assertEquals(ConvMark2.INVALID, mixed.mark)
        assertNull(mixed.result)

        val nan = UnitConvCore2.convert(Double.NaN, "m", "km")
        assertEquals(ConvMark2.INVALID, nan.mark)
        assertNull(nan.result)
    }

    /** 统计：长度 / 质量 / 温度与非法支路分项对账；Empty 全零。 */
    @Test
    fun statsRecorderSnapshotAndEmptyBaseline() {
        val recorder = UnitConv2Stats2Recorder()
        recorder.record(UnitConvCore2.convert(1000.0, "m", "km"))
        recorder.record(UnitConvCore2.convert(1.0, "kg", "g"))
        recorder.record(UnitConvCore2.convert(0.0, "c", "f"))
        recorder.record(UnitConvCore2.convert(1.0, "m", "xyz"))
        val stats = recorder.snapshot()
        assertEquals(4, stats.rounds)
        assertEquals(1, stats.lengthCount)
        assertEquals(1, stats.massCount)
        assertEquals(1, stats.tempCount)
        assertEquals(3, stats.plainCount)
        assertEquals(0, stats.assumedCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0, UnitConv2Stats2.Empty.rounds)
        assertEquals(0, UnitConv2Stats2.Empty.tempCount)
    }
}
