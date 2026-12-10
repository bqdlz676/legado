package io.legado.app.core.a2.cardx2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * cardx2 三件（Layout / Truncate / CardStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：四区高度分配；总高不足标 overflow 并给最小可行高；
 * 区高为负判 invalid；按行数上限截断并加省略号标 ellipsis；断点落在标点收尾
 * 标 cleanCut；上限非正判 invalid；统计 overflow / ellipsis / cleanCut / invalid
 * 计数与平均保留行数对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Cardx2Test {

    /** 正常：四区需求原样分配，总高足够不溢出。 */
    @Test
    fun layoutFitsWithoutOverflow() {
        val r = Layout.solve(titleH = 40, bodyH = 120, bylineH = 30, footerH = 24, totalHeight = 220)
        assertFalse(r.invalid)
        assertFalse(r.overflow)
        assertEquals(40, r.zones.title)
        assertEquals(120, r.zones.body)
        assertEquals(30, r.zones.byline)
        assertEquals(24, r.zones.footer)
        assertEquals(214, r.minFeasibleHeight)
    }

    /** 边界：总高不足标 overflow，最小可行高为四区需求之和。 */
    @Test
    fun layoutOverflowReportsMinimumHeight() {
        val r = Layout.solve(titleH = 40, bodyH = 120, bylineH = 30, footerH = 24, totalHeight = 160)
        assertTrue(r.overflow)
        assertFalse(r.invalid)
        assertEquals(214, r.minFeasibleHeight)
    }

    /** 非法：任一区高为负判 invalid，四区归零。 */
    @Test
    fun negativeZoneHeightIsInvalid() {
        val r = Layout.solve(titleH = -1, bodyH = 120, bylineH = 30, footerH = 24, totalHeight = 220)
        assertTrue(r.invalid)
        assertEquals(0, r.zones.body)
        assertEquals(0, r.minFeasibleHeight)
    }

    /** 非法：总高为负同样判 invalid。 */
    @Test
    fun negativeTotalHeightIsInvalid() {
        val r = Layout.solve(titleH = 40, bodyH = 120, bylineH = 30, footerH = 24, totalHeight = -8)
        assertTrue(r.invalid)
    }

    /** 正常：行数未超上限原样返回，不追加省略号。 */
    @Test
    fun truncateUnderLimitKeptWhole() {
        val r = Truncate.apply(listOf("第一行", "第二行"), 3)
        assertFalse(r.invalid)
        assertFalse(r.ellipsis)
        assertTrue(r.cleanCut)
        assertEquals(2, r.keptLines)
    }

    /** 边界：超行截断，末行追加省略号，保留行数等于上限。 */
    @Test
    fun truncateOverLimitAddsEllipsis() {
        val r = Truncate.apply(listOf("甲", "乙", "丙", "丁"), 2)
        assertTrue(r.ellipsis)
        assertEquals(2, r.keptLines)
        assertEquals("乙…", r.lines[1])
    }

    /** 正常：保留末行以标点收尾，断点干净标 cleanCut。 */
    @Test
    fun cleanCutWhenLastLineEndsWithPunct() {
        val r = Truncate.apply(listOf("开头一句。", "第二行"), 1)
        assertTrue(r.cleanCut)
    }

    /** 边界：保留末行落在词中，断点不干净标 cleanCut 为 false。 */
    @Test
    fun uncleanCutWhenLastLineMidWord() {
        val r = Truncate.apply(listOf("一段没有标点的正文", "第二行"), 1)
        assertFalse(r.cleanCut)
    }

    /** 非法：行数上限非正判 invalid，返空表。 */
    @Test
    fun nonPositiveLineLimitIsInvalid() {
        val r = Truncate.apply(listOf("甲", "乙"), 0)
        assertTrue(r.invalid)
        assertTrue(r.lines.isEmpty())
        assertEquals(0, r.keptLines)
    }

    /** 对账：布局 overflow 与 invalid 分别入账。 */
    @Test
    fun statsCountLayoutOverflowAndInvalid() {
        val recorder = CardStatsRecorder()
        recorder.recordLayout(Layout.solve(40, 120, 30, 24, 160))
        recorder.recordLayout(Layout.solve(-1, 120, 30, 24, 220))
        val s = recorder.snapshot()
        assertEquals(2L, s.layoutCount)
        assertEquals(1L, s.overflowCount)
        assertEquals(1L, s.invalidCount)
    }

    /** 对账：截断 ellipsis 与 cleanCut 分开计数；平均保留行数按截断次数摊。 */
    @Test
    fun statsCountTruncateFlagsAndAverage() {
        val recorder = CardStatsRecorder()
        recorder.recordTruncate(Truncate.apply(listOf("甲", "乙", "丙"), 2))
        recorder.recordTruncate(Truncate.apply(listOf("只有一行"), 3))
        val s = recorder.snapshot()
        assertEquals(1L, s.ellipsisCount)
        assertEquals(1L, s.cleanCutCount)
        assertEquals(1.5, s.avgKeptLines, 1e-9)
    }

    /** 对账：invalid 截断不计保留行口径；空基线不除零。 */
    @Test
    fun invalidTruncateExcludedFromAverage() {
        val recorder = CardStatsRecorder()
        recorder.recordTruncate(Truncate.apply(listOf("甲"), 0))
        val s = recorder.snapshot()
        assertEquals(1L, s.invalidCount)
        assertEquals(0.0, s.avgKeptLines, 1e-9)
        assertEquals(0L, CardStats.Empty.layoutCount)
    }
}
