package io.legado.app.core.a2.unit2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * unit2 三件（UnitConverter2 / UnitTable2 / UnitStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：先折基准再折目标；同量纲方可互算；古制与年代未明
 * 记推定；负量纲与越界钳制；未收录 / 跨量纲 / 非有限输入判非法；三档精度修约；
 * 统计分项对账。
 */
class Unit2Test {

    /** 正常：1 公里 = 1000 米，长度 PLAIN。 */
    @Test
    fun modernLengthPlain() {
        val result = UnitConverter2.convert(1.0, "公里", "米")
        assertEquals(1000.0, result.value, 1e-9)
        assertEquals(UnitMark2.PLAIN, result.mark)
        assertEquals(UnitKind2.LENGTH, result.kind)
    }

    /** 正常：1 千克 = 1000 克，重量 PLAIN。 */
    @Test
    fun modernWeightPlain() {
        val result = UnitConverter2.convert(1.0, "千克", "克")
        assertEquals(1000.0, result.value, 1e-9)
        assertEquals(UnitMark2.PLAIN, result.mark)
        assertEquals(UnitKind2.WEIGHT, result.kind)
    }

    /** 正常：1 升 = 1000 毫升，容量 PLAIN。 */
    @Test
    fun modernCapacityPlain() {
        val result = UnitConverter2.convert(1.0, "升", "毫升")
        assertEquals(1000.0, result.value, 1e-9)
        assertEquals(UnitMark2.PLAIN, result.mark)
        assertEquals(UnitKind2.CAPACITY, result.kind)
    }

    /** 正常：别名命中，2 km = 2000 m。 */
    @Test
    fun aliasLookup() {
        val result = UnitConverter2.convert(2.0, "km", "m")
        assertEquals(2000.0, result.value, 1e-9)
        assertEquals(UnitMark2.PLAIN, result.mark)
    }

    /** 边界：粗算档位 2 位小数，1 寸 ≈ 0.03 米。 */
    @Test
    fun roughPrecision() {
        val result = UnitConverter2.convert(1.0, "寸", "米", precision = Precision2.ROUGH)
        assertEquals(0.03, result.value, 1e-9)
    }

    /** 边界：精算档位 8 位小数，1 尺 ≈ 0.33333333 米。 */
    @Test
    fun finePrecision() {
        val result = UnitConverter2.convert(1.0, "尺", "米", precision = Precision2.FINE)
        assertEquals(0.33333333, result.value, 1e-9)
    }

    /** 推定：1 斤 = 500 克，年代未明按古制系数推定，ASSUMED。 */
    @Test
    fun ancientJinAssumed() {
        val result = UnitConverter2.convert(1.0, "斤", "克")
        assertEquals(500.0, result.value, 1e-9)
        assertEquals(UnitMark2.ASSUMED, result.mark)
        assertEquals(Era2.ANCIENT, result.assumedEra)
    }

    /** 推定：古制两折现代克，古今混算记 ASSUMED，1 两 = 50 克。 */
    @Test
    fun mixedEraAssumed() {
        val result = UnitConverter2.convert(1.0, "两", "克")
        assertEquals(50.0, result.value, 1e-9)
        assertEquals(UnitMark2.ASSUMED, result.mark)
    }

    /** 推定：2 斗 = 20 升，同属古制且年代未明，ASSUMED。 */
    @Test
    fun ancientPairAssumed() {
        val result = UnitConverter2.convert(2.0, "斗", "升")
        assertEquals(20.0, result.value, 1e-9)
        assertEquals(UnitMark2.ASSUMED, result.mark)
    }

    /** 非法：未收录单位判 INVALID。 */
    @Test
    fun unknownUnitInvalid() {
        val result = UnitConverter2.convert(1.0, "英寻", "米")
        assertEquals(UnitMark2.INVALID, result.mark)
        assertEquals(0.0, result.value, 1e-9)
    }

    /** 非法：长度与重量两类量纲不可互算，判 INVALID。 */
    @Test
    fun crossKindInvalid() {
        val result = UnitConverter2.convert(1.0, "米", "克")
        assertEquals(UnitMark2.INVALID, result.mark)
    }

    /** 非法：输入 NaN 判 INVALID。 */
    @Test
    fun nanInvalid() {
        val result = UnitConverter2.convert(Double.NaN, "斤", "克")
        assertEquals(UnitMark2.INVALID, result.mark)
    }

    /** 钳制：负换算量纲钳到 0，记 CLAMPED。 */
    @Test
    fun negativeClamped() {
        val result = UnitConverter2.convert(-1.0, "斤", "克")
        assertEquals(0.0, result.value, 1e-9)
        assertEquals(UnitMark2.CLAMPED, result.mark)
    }

    /** 正常：同单位换算回自身，3 升 = 3 升，PLAIN。 */
    @Test
    fun sameUnitIdentity() {
        val result = UnitConverter2.convert(3.0, "升", "升")
        assertEquals(3.0, result.value, 1e-9)
        assertEquals(UnitMark2.PLAIN, result.mark)
        assertNull(result.assumedEra)
    }

    /** 正常：累加器对账换算 / 三态分桶 / 量纲分桶与年代未明计数；Empty 基线全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val recorder = UnitStats2Recorder()
        recorder.recordResult(UnitMark2.PLAIN, UnitKind2.LENGTH, eraUnknown = false)
        recorder.recordResult(UnitMark2.ASSUMED, UnitKind2.WEIGHT, eraUnknown = true)
        recorder.recordResult(UnitMark2.CLAMPED, UnitKind2.CAPACITY, eraUnknown = false)
        recorder.recordResult(UnitMark2.INVALID, UnitKind2.LENGTH, eraUnknown = false)
        val stats = recorder.snapshot()
        assertEquals(4, stats.conversionCount)
        assertEquals(1, stats.plainCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(2, stats.lengthCount)
        assertEquals(1, stats.weightCount)
        assertEquals(1, stats.capacityCount)
        assertEquals(1, stats.eraUnknownCount)
        assertEquals(UnitStats2.Empty, UnitStats2.snapshot(0, 0, 0, 0, 0, 0, 0, 0, 0))
    }
}
