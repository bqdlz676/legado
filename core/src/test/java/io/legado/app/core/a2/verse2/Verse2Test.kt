package io.legado.app.core.a2.verse2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * verse2 三件（Tone / Meter / VerseStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：一二声平、三四声仄；多音字取首选标 polyphone；非汉字与
 * 表外字返 unknown；四型按句数与句宽归位，字数不符标 malformed；平仄违律按位计数，
 * unknown 位不计违律；统计逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Verse2Test {

    /** 正常：阴平、阳平归平声。 */
    @Test
    fun pingTonesClassifiedAsPing() {
        assertEquals(ToneKind.PING, ToneTeller.tell('山').kind)
        assertEquals(ToneKind.PING, ToneTeller.tell('人').kind)
    }

    /** 正常：上声、去声归仄声。 */
    @Test
    fun obliqueTonesClassifiedAsZe() {
        assertEquals(ToneKind.ZE, ToneTeller.tell('水').kind)
        assertEquals(ToneKind.ZE, ToneTeller.tell('月').kind)
    }

    /** 正常：多音字取首选声调并打 polyphone 标记。 */
    @Test
    fun polyphoneKeepsPreferredTone() {
        val outcome = ToneTeller.tell('行')
        assertTrue(outcome.polyphone)
        assertEquals(ToneKind.PING, outcome.kind)
        assertFalse(outcome.unknown)
    }

    /** 边界：拉丁字母非汉字返 unknown，不计平仄。 */
    @Test
    fun latinCharIsUnknown() {
        val outcome = ToneTeller.tell('A')
        assertTrue(outcome.unknown)
        assertEquals(ToneKind.UNKNOWN, outcome.kind)
        assertFalse(outcome.polyphone)
    }

    /** 非法（表外）：CJK 生僻字查无声调，返 unknown 不猜平仄。 */
    @Test
    fun unmappedCjkCharIsUnknown() {
        val outcome = ToneTeller.tell('龘')
        assertTrue(outcome.unknown)
        assertEquals(ToneKind.UNKNOWN, outcome.kind)
    }

    /** 正常：整串逐字判定顺序与原串一致。 */
    @Test
    fun textOrderPreserved() {
        val outcomes = ToneTeller.tellText("山水")
        assertEquals(listOf(ToneKind.PING, ToneKind.ZE), outcomes.map { it.kind })
    }

    /** 正常：五言绝句按谱归位，无违律位。 */
    @Test
    fun fiveCharQuatrainMatches() {
        val lines = listOf("海月天山水", "人来水月山", "山风心海月", "夜静林明愁")
        val report = MeterDetector.detect(lines)
        assertEquals(MeterKind.WU_JUE, report.kind)
        assertFalse(report.malformed)
        assertEquals(0, report.violations)
        assertTrue(report.violationPositions.isEmpty())
    }

    /** 正常：七言绝句按谱归位。 */
    @Test
    fun sevenCharQuatrainMatches() {
        val lines = listOf(
            "山人水月天来雪", "海月林明上下山", "马手江书诗远古", "花开夜暮静人愁",
        )
        val report = MeterDetector.detect(lines)
        assertEquals(MeterKind.QI_JUE, report.kind)
        assertFalse(report.malformed)
        assertEquals(0, report.violations)
    }

    /** 正常：八句五言归五言律诗。 */
    @Test
    fun fiveCharRegularMatches() {
        val quatrain = listOf("海月天山水", "人来水月山", "山风心海月", "夜静林明愁")
        val report = MeterDetector.detect(quatrain + quatrain)
        assertEquals(MeterKind.WU_LV, report.kind)
        assertFalse(report.malformed)
        assertEquals(8, report.expectedLines)
    }

    /** 正常：八句七言归七言律诗。 */
    @Test
    fun sevenCharRegularMatches() {
        val quatrain = listOf(
            "山人水月天来雪", "海月林明上下山", "马手江书诗远古", "花开夜暮静人愁",
        )
        val report = MeterDetector.detect(quatrain + quatrain)
        assertEquals(MeterKind.QI_LV, report.kind)
        assertFalse(report.malformed)
    }

    /** 非法：句数不符四型，标 malformed，不套最近谱。 */
    @Test
    fun wrongLineCountIsMalformed() {
        val report = MeterDetector.detect(listOf("海月天山水", "人来水月山", "山风心海月"))
        assertTrue(report.malformed)
        assertNull(report.kind)
        assertEquals(3, report.lineCount)
    }

    /** 非法：句宽不符五/七言，标 malformed。 */
    @Test
    fun wrongCharWidthIsMalformed() {
        val report = MeterDetector.detect(listOf("海月天山水林", "人来水月山", "山风心海月", "夜静林明愁"))
        assertTrue(report.malformed)
        assertNull(report.kind)
    }

    /** 违律：首字应仄而平，记违律位平铺下标 0。 */
    @Test
    fun toneViolationPositionCounted() {
        val lines = listOf("山月天山水", "人来水月山", "山风心海月", "夜静林明愁")
        val report = MeterDetector.detect(lines)
        assertEquals(1, report.violations)
        assertEquals(listOf(0), report.violationPositions)
    }

    /** 边界：表外字占位记 unknownSlots，不计违律。 */
    @Test
    fun unknownSlotNotCountedAsViolation() {
        val lines = listOf("海月龘山水", "人来水月山", "山风心海月", "夜静林明愁")
        val report = MeterDetector.detect(lines)
        assertEquals(1, report.unknownSlots)
        assertEquals(0, report.violations)
    }

    /** 对账：检测数、分型、malformed、polyphone、unknown 逐项累加。 */
    @Test
    fun statsCountEachBreakdown() {
        val recorder = VerseStatsRecorder()
        val good = MeterDetector.detect(
            listOf("海月天山水", "人来水月山", "山风心海月", "夜静林明愁"),
        )
        val bad = MeterDetector.detect(listOf("海月天山水", "人来水月山"))
        recorder.recordMeter(good)
        recorder.recordMeter(bad)
        recorder.recordTones(ToneTeller.tellText("行龘A"))
        val stats = recorder.snapshot()
        assertEquals(2L, stats.detectedCount)
        assertEquals(1L, stats.malformedCount)
        assertEquals(1L, stats.byKind[MeterKind.WU_JUE])
        assertEquals(1L, stats.polyphoneCount)
        assertEquals(2L, stats.unknownCount)
    }

    /** 兜底：空基线各项归零、分型表为空。 */
    @Test
    fun emptyBaselineIsZeroed() {
        val stats = VerseStatsRecorder().snapshot()
        assertEquals(VerseStats.Empty, stats)
        assertTrue(stats.byKind.isEmpty())
    }
}
