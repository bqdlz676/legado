package io.legado.app.core.a2.solarcolor2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * solarcolor2 三包件（Jieqi / Named / SolarColorStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：序号越界取模标 wrapped；进度非有限标 invalid；
 * 色名未命中返中性灰标 unknown；统计快照与操作逐项对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class SolarColor2Test {

    /** 正常：进度 0 取本节气基准色，不带 wrapped/invalid。 */
    @Test
    fun termZeroProgressReturnsBase() {
        val result = Jieqi.color(0, 0.0)
        assertFalse(result.wrapped)
        assertFalse(result.invalid)
        assertEquals(0, result.termIndex)
        assertEquals(0xFF6C8F6E.toInt(), result.argb)
    }

    /** 正常：进度 1 取下一节气基准色，线性插值端点对齐。 */
    @Test
    fun termFullProgressReturnsNextBase() {
        val result = Jieqi.color(0, 1.0)
        assertFalse(result.invalid)
        val next = Jieqi.color(1, 0.0)
        assertEquals(next.argb, result.argb)
    }

    /** 正常：进度 0.5 三通道落在两基准色中点附近。 */
    @Test
    fun midProgressInterpolatesChannels() {
        val result = Jieqi.color(0, 0.5)
        val r = (result.argb ushr 16) and 0xFF
        val g = (result.argb ushr 8) and 0xFF
        val b = result.argb and 0xFF
        assertEquals(118, r) // (108+128)/2
        assertEquals(150, g) // (143+158)/2
        assertEquals(138, b) // (110+166)/2
    }

    /** 边界：末位节气大寒的邻节气环形回到立春，不越界不空指针。 */
    @Test
    fun lastTermNeighborWrapsToFirst() {
        val result = Jieqi.color(23, 1.0)
        val first = Jieqi.color(0, 0.0)
        assertEquals(first.argb, result.argb)
        assertFalse(result.wrapped)
    }

    /** 非法线：负序号经取模归一，标 wrapped，归一序号落位正确。 */
    @Test
    fun negativeIndexWrappedAndNormalized() {
        val result = Jieqi.color(-1, 0.0)
        assertTrue(result.wrapped)
        assertEquals(23, result.termIndex)
    }

    /** 非法线：序号 ≥24 经取模归一，标 wrapped。 */
    @Test
    fun overRangeIndexWrappedAndNormalized() {
        val result = Jieqi.color(25, 0.0)
        assertTrue(result.wrapped)
        assertEquals(1, result.termIndex)
    }

    /** 非法线：进度 NaN 判 invalid，归 0 进度取基准色，不抛异常。 */
    @Test
    fun nanProgressIsInvalid() {
        val result = Jieqi.color(3, Double.NaN)
        assertTrue(result.invalid)
        val base = Jieqi.color(3, 0.0)
        assertEquals(base.argb, result.argb)
    }

    /** 边界：进度 >1 钳回 1，不抛异常；进度非法标记不串到越界序号上。 */
    @Test
    fun overOneProgressClampedToFull() {
        val result = Jieqi.color(4, 2.0)
        assertFalse(result.invalid)
        assertEquals(Jieqi.color(5, 0.0).argb, result.argb)
    }

    /** 边界：进度 <0 钳回 0。 */
    @Test
    fun negativeProgressClampedToZero() {
        val result = Jieqi.color(4, -1.0)
        assertEquals(Jieqi.color(4, 0.0).argb, result.argb)
    }

    /** 正常：收录色名查表命中，argb 与表内 RGB 一致。 */
    @Test
    fun knownNameLookupHits() {
        val result = Named.lookup("胭脂")
        assertTrue(result.known)
        assertEquals(0xFF982830.toInt(), result.argb)
    }

    /** 非法线：未收录色名返中性灰，标 known=false（unknown 支路）。 */
    @Test
    fun unknownNameReturnsNeutralGray() {
        val result = Named.lookup("并不存在的颜色")
        assertFalse(result.known)
        assertEquals(0xFF808080.toInt(), result.argb)
    }

    /** 非法线：空白名走 unknown 支路，不除零不空指针。 */
    @Test
    fun blankNameIsUnknown() {
        assertFalse(Named.lookup("   ").known)
        assertFalse(Named.lookup("").known)
    }

    /** 口径：传统色名表至少收录 36 个，满足派单下限。 */
    @Test
    fun namedTableAtLeastThirtySix() {
        assertTrue(Named.size >= 36)
    }

    /** 对账：节气 wrapped/invalid 与色名 unknown 逐项进画像，亮度随命中累加。 */
    @Test
    fun recorderBranchesMatchOperations() {
        val recorder = SolarColorStatsRecorder()
        recorder.recordJieqi(Jieqi.color(-2, 0.0)) // wrapped
        recorder.recordJieqi(Jieqi.color(2, Double.NaN)) // invalid
        recorder.recordNamed(Named.lookup("月白")) // known
        recorder.recordNamed(Named.lookup("查无此色")) // unknown
        val stats = recorder.snapshot()
        assertEquals(4L, stats.pickCalls)
        assertEquals(1L, stats.wrapped)
        assertEquals(1L, stats.invalid)
        assertEquals(1L, stats.unknown)
        assertTrue(stats.averageBrightness in 0.0..1.0)
        assertEquals(2L, stats.termDistribution.size.toLong())
    }

    /** 边界：空快照各项归零、分布为空，平均亮度 0 不除零。 */
    @Test
    fun emptyStatsZeroed() {
        assertEquals(0L, SolarColorStats.Empty.pickCalls)
        assertEquals(0L, SolarColorStats.Empty.wrapped)
        assertEquals(0.0, SolarColorStats.Empty.averageBrightness, 1e-9)
        assertTrue(SolarColorStats.Empty.termDistribution.isEmpty())
    }
}
