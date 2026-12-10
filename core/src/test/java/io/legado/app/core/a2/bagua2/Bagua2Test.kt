package io.legado.app.core.a2.bagua2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * bagua2 三件（Trigram / Hexagram / BaguaStats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：爻序自下而上，初爻作低位；爻数不为 3 判 invalid；非阴阳值
 * 判 invalid 取阳；上下卦合成 0..63，越界标 clamped；错卦六爻全变、综卦上下颠倒。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Bagua2Test {

    /** 正常：三阳爻合成乾卦，序号 7。 */
    @Test
    fun allYangIsQian() {
        val trigram = TrigramEncoder.encode(listOf(1, 1, 1))
        assertEquals(7, trigram.index)
        assertFalse(trigram.invalid)
        assertEquals("乾", TrigramEncoder.nameOf(7))
    }

    /** 正常：三阴爻合成坤卦，序号 0。 */
    @Test
    fun allYinIsKun() {
        val trigram = TrigramEncoder.encode(listOf(0, 0, 0))
        assertEquals(0, trigram.index)
        assertEquals("坤", TrigramEncoder.nameOf(0))
    }

    /** 正常：初爻独阳（初、二、三 = 1,0,0）为艮卦，序号 1。 */
    @Test
    fun bottomSingleYangIsGen() {
        val trigram = TrigramEncoder.encode(listOf(1, 0, 0))
        assertEquals(1, trigram.index)
        assertEquals("艮", TrigramEncoder.nameOf(1))
    }

    /** 非法输入：爻数不为 3 判 invalid，缺爻位按阳爻补。 */
    @Test
    fun wrongYaoCountIsInvalid() {
        val trigram = TrigramEncoder.encode(listOf(1, 0))
        assertTrue(trigram.invalid)
        // 缺第三位补阳：index = 1 + 0 + 4 = 5
        assertEquals(5, trigram.index)
    }

    /** 非法输入：爻值非阴阳判 invalid，该位取阳并计入 corrected。 */
    @Test
    fun nonYinYangValueFallsBackToYang() {
        val trigram = TrigramEncoder.encode(listOf(2, 0, 1))
        assertTrue(trigram.invalid)
        assertEquals(1, trigram.corrected)
        // 第一位 2 改阳：1 + 0 + 4 = 5
        assertEquals(5, trigram.index)
    }

    /** 正常：下乾上乾合成第 63 卦，下卦 7、上卦 7。 */
    @Test
    fun twoQianFormTopHexagram() {
        val lower = TrigramEncoder.encode(listOf(1, 1, 1))
        val upper = TrigramEncoder.encode(listOf(1, 1, 1))
        val hex = HexagramBuilder.build(lower, upper)
        assertEquals(63, hex.index)
        assertEquals(7, hex.lower)
        assertEquals(7, hex.upper)
        assertFalse(hex.clamped)
    }

    /** 正常：下坤上坤合成第 0 卦。 */
    @Test
    fun twoKunFormBottomHexagram() {
        val lower = TrigramEncoder.encode(listOf(0, 0, 0))
        val upper = TrigramEncoder.encode(listOf(0, 0, 0))
        val hex = HexagramBuilder.build(lower, upper)
        assertEquals(0, hex.index)
    }

    /** 防御：合成序号越界钳回 [0,63] 并标 clamped。 */
    @Test
    fun outOfRangeIndexIsClamped() {
        val lower = TrigramResult(99, invalid = false, corrected = 0)
        val upper = TrigramResult(0, invalid = false, corrected = 0)
        val hex = HexagramBuilder.build(lower, upper)
        assertTrue(hex.clamped)
        assertEquals(63, hex.index)
    }

    /** 非法传播：上下卦任一非法，成卦结果判 invalid。 */
    @Test
    fun invalidTrigramPropagatesToHexagram() {
        val bad = TrigramEncoder.encode(listOf(2, 0, 1))
        val good = TrigramEncoder.encode(listOf(1, 1, 1))
        assertTrue(HexagramBuilder.build(bad, good).invalid)
        assertTrue(HexagramBuilder.build(good, bad).invalid)
    }

    /** 正常：乾 63 与坤 0 六爻全变，判错卦关系 CONTRARY。 */
    @Test
    fun complementaryHexagramsAreContrary() {
        val a = HexagramResult(63, 7, 7, clamped = false, invalid = false)
        val b = HexagramResult(0, 0, 0, clamped = false, invalid = false)
        assertEquals(Relation.CONTRARY, HexagramBuilder.relationOf(a, b))
        assertEquals(0, HexagramBuilder.contraryIndex(63))
    }

    /** 正常：初爻独阳的卦 1，上下颠倒后为 32，判综卦关系 INVERTED。 */
    @Test
    fun reversedHexagramsAreInverted() {
        val a = HexagramResult(1, 1, 0, clamped = false, invalid = false)
        val b = HexagramResult(32, 0, 4, clamped = false, invalid = false)
        assertEquals(Relation.INVERTED, HexagramBuilder.relationOf(a, b))
        assertEquals(32, HexagramBuilder.invertedIndex(1))
    }

    /** 正常：两卦既非错也非综，判 NONE，不计 related。 */
    @Test
    fun unrelatedHexagramsAreNone() {
        val a = HexagramResult(5, 5, 0, clamped = false, invalid = false)
        val b = HexagramResult(10, 2, 1, clamped = false, invalid = false)
        assertEquals(Relation.NONE, HexagramBuilder.relationOf(a, b))
    }

    /** 正常：画像累计 related / clamped / invalid 计数，上下卦分布各计一次。 */
    @Test
    fun statsAccumulatesRelationsAndDistribution() {
        val recorder = BaguaStatsRecorder()
        val qian = TrigramResult(7, invalid = false, corrected = 0)
        val kun = TrigramResult(0, invalid = false, corrected = 0)
        val top = HexagramBuilder.build(qian, qian)
        val bottom = HexagramBuilder.build(kun, kun)
        recorder.record(top, HexagramBuilder.relationOf(top, bottom))
        recorder.record(bottom, Relation.NONE)
        val stats = recorder.snapshot()
        assertEquals(2, stats.hexagramCount)
        assertEquals(1, stats.relatedCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(2, stats.trigramDistribution.getValue(7))
        assertEquals(2, stats.trigramDistribution.getValue(0))
    }

    /** 边界：空基线计数归零、分布空表。 */
    @Test
    fun emptyBaselineIsAllZero() {
        val empty = BaguaStats.Empty
        assertEquals(0L, empty.hexagramCount)
        assertEquals(0, empty.trigramDistribution.size)
    }
}
