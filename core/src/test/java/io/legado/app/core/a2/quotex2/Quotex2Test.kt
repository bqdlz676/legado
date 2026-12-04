package io.legado.app.core.a2.quotex2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * quotex2 三件（Excerpt / Attach / QuoteStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：按句读切句且单段不超字数上限；引语内部不断开；
 * 单句超上限硬切标 resplit；上限非正或原文空白判 invalid；出处缺页码标
 * noPage 仍可用，书名章节空判 invalid；统计 resplit / noPage / invalid 计数
 * 与平均摘录长度对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Quotex2Test {

    /** 正常：两句按句号切分为两段，句读随前句保留。 */
    @Test
    fun splitBySentenceEnding() {
        val r = Excerpt.split("关关雎鸠，在河之洲。窈窕淑女，君子好逑。", 20)
        assertFalse(r.invalid)
        assertFalse(r.resplit)
        assertEquals(2, r.parts.size)
        assertEquals("关关雎鸠，在河之洲。", r.parts[0])
        assertEquals("窈窕淑女，君子好逑。", r.parts[1])
    }

    /** 正常：单段未超上限原样保留，不硬切。 */
    @Test
    fun shortSegmentKeptWhole() {
        val r = Excerpt.split("短短一句。", 20)
        assertEquals(1, r.parts.size)
        assertEquals("短短一句。", r.parts[0])
    }

    /** 边界：单句本身超上限，按字数硬切并标 resplit。 */
    @Test
    fun overlongSentenceResplitByChars() {
        val r = Excerpt.split("一二三四五六七八九十", 4)
        assertTrue(r.resplit)
        assertFalse(r.invalid)
        assertEquals(3, r.parts.size)
        assertEquals("一二三四", r.parts[0])
        assertEquals("五六七八", r.parts[1])
        assertEquals("九十", r.parts[2])
    }

    /** 非法：字数上限非正判 invalid，返空表。 */
    @Test
    fun nonPositiveLimitIsInvalid() {
        val r = Excerpt.split("随便一段", 0)
        assertTrue(r.invalid)
        assertTrue(r.parts.isEmpty())
    }

    /** 非法：原文空白判 invalid。 */
    @Test
    fun blankTextIsInvalid() {
        val r = Excerpt.split("   ", 20)
        assertTrue(r.invalid)
        assertTrue(r.parts.isEmpty())
    }

    /** 正常：引语括号内的句读不参与断开，整段引语照录。 */
    @Test
    fun quotedSpanKeptWhole() {
        val r = Excerpt.split("他说：「关关雎鸠。在河之洲。」随后落座。", 20)
        assertFalse(r.invalid)
        assertEquals(2, r.parts.size)
        assertEquals("他说：「关关雎鸠。在河之洲。」", r.parts[0])
        assertEquals("随后落座。", r.parts[1])
    }

    /** 正常：书名章节页码三要素齐全，出处可用。 */
    @Test
    fun fullAttachIsUsable() {
        val a = Attach.of("诗经", "周南·关雎", "12")
        assertFalse(a.invalid)
        assertFalse(a.noPage)
        assertTrue(a.usable)
    }

    /** 边界：缺页码标 noPage，出处主体仍可用。 */
    @Test
    fun missingPageIsNoPageButUsable() {
        val a = Attach.of("诗经", "周南·关雎", null)
        assertTrue(a.noPage)
        assertFalse(a.invalid)
        assertTrue(a.usable)
    }

    /** 非法：缺书名判 invalid。 */
    @Test
    fun missingBookTitleIsInvalid() {
        val a = Attach.of("  ", "周南·关雎", "12")
        assertTrue(a.invalid)
        assertFalse(a.usable)
    }

    /** 非法：缺章节判 invalid。 */
    @Test
    fun missingChapterIsInvalid() {
        val a = Attach.of("诗经", "", "12")
        assertTrue(a.invalid)
    }

    /** 对账：有效切分计入摘录数；resplit 单独入账；均值按段字数摊。 */
    @Test
    fun statsCountExcerptsAndResplit() {
        val recorder = QuoteStatsRecorder()
        recorder.record(Excerpt.split("甲乙方。", 10))
        recorder.record(Excerpt.split("一二三四五六七八九十", 4))
        val s = recorder.snapshot()
        assertEquals(2L, s.excerptCount)
        assertEquals(1L, s.resplitCount)
        assertTrue(s.avgExcerptLength > 0.0)
    }

    /** 对账：出处 noPage 与 invalid 分别累计；invalid 出处不计 noPage。 */
    @Test
    fun statsAttachFlagsSeparately() {
        val recorder = QuoteStatsRecorder()
        recorder.record(Attach.of("诗经", "关雎", null))
        recorder.record(Attach.of("", "关雎", "1"))
        val s = recorder.snapshot()
        assertEquals(1L, s.noPageCount)
        assertEquals(1L, s.invalidCount)
    }

    /** 对账：invalid 切分不计摘录数与字数口径；空基线不除零。 */
    @Test
    fun invalidSplitExcludedFromAverage() {
        val recorder = QuoteStatsRecorder()
        recorder.record(Excerpt.split("", 0))
        val s = recorder.snapshot()
        assertEquals(0L, s.excerptCount)
        assertEquals(1L, s.invalidCount)
        assertEquals(0.0, s.avgExcerptLength, 1e-9)
        assertEquals(0L, QuoteStats.Empty.excerptCount)
    }
}
