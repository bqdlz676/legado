package io.legado.app.core.a2.gloss2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * gloss2 三件（GlossModel / GlossParser / GlossStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：括注按注类关键字摘出、注文与正文分离；方括 / 圆括 / 圈码 / 上标
 * 注号归一直方；注号回填配平，悬空引用与孤儿条目分别标注；空串判非法；统计对账。
 */
class Gloss2Test {

    /** 正常：全角圆括注按「注」类关键字摘出，净正文只剩正文。 */
    @Test
    fun inlineFullWidthNoteExtracted() {
        val report = GlossParser.parseInline("正文（注：参见校本）")
        assertEquals("正文", report.body)
        assertEquals(1, report.inlineNotes.size)
        assertEquals("注", report.inlineNotes.first().keyword)
        assertEquals("参见校本", report.inlineNotes.first().text)
        assertTrue(report.refs.isEmpty())
    }

    /** 边界：非注类括号内容原样保留在正文，不摘为括注。 */
    @Test
    fun nonNoteParenKeptInBody() {
        val report = GlossParser.parseInline("正文（甲乙丙）")
        assertEquals("正文（甲乙丙）", report.body)
        assertTrue(report.inlineNotes.isEmpty())
    }

    /** 正常：半角方括注号 [1] 摘出，正文保留其余文字。 */
    @Test
    fun halfWidthBracketRefExtracted() {
        val report = GlossParser.parseInline("正文[1]后")
        assertEquals("正文后", report.body)
        assertEquals(1, report.refs.size)
        assertEquals("1", report.refs.first().id)
        assertEquals("[1]", report.refs.first().raw)
    }

    /** 推定：圈码注号归一直方，标记 ASSUMED。 */
    @Test
    fun circledRefExtracted() {
        val report = GlossParser.parseInline("正文①后")
        assertEquals("正文后", report.body)
        assertEquals("1", report.refs.first().id)
        assertEquals(GlossMark2.ASSUMED, report.mark)
    }

    /** 推定：连续上标数字串归一直方。 */
    @Test
    fun superscriptRefExtracted() {
        val report = GlossParser.parseInline("正文¹²后")
        assertEquals("正文后", report.body)
        assertEquals("12", report.refs.first().id)
    }

    /** 正常：注文条目行 `1：注文` 解析出注号与注文。 */
    @Test
    fun entryLineParsed() {
        val entry = GlossParser.parseEntryLine("1：参见校本")
        assertEquals("1", entry?.id)
        assertEquals("参见校本", entry?.text)
    }

    /** 正常：引用与条目注号回填配平。 */
    @Test
    fun bindMatchesRefAndEntry() {
        val refs = listOf(GlossRef2(id = "1", bodyIndex = 2, raw = "[1]"))
        val entries = listOf(GlossEntry2(id = "1", text = "校本", sourceLine = 3))
        val bind = GlossParser.bind(refs, entries)
        assertEquals("校本", bind.matched["1"])
        assertTrue(bind.danglingRefs.isEmpty())
        assertTrue(bind.orphanEntries.isEmpty())
    }

    /** 悬空：正文引用了注号但无对应注文，列入 danglingRefs。 */
    @Test
    fun danglingRefReported() {
        val refs = listOf(GlossRef2(id = "2", bodyIndex = 2, raw = "[2]"))
        val bind = GlossParser.bind(refs, emptyList())
        assertTrue(bind.matched.isEmpty())
        assertEquals(listOf("2"), bind.danglingRefs)
        assertTrue(bind.orphanEntries.isEmpty())
    }

    /** 孤儿：有条目但正文未引用，列入 orphanEntries。 */
    @Test
    fun orphanEntryReported() {
        val entries = listOf(GlossEntry2(id = "3", text = "残注", sourceLine = 9))
        val bind = GlossParser.bind(emptyList(), entries)
        assertTrue(bind.matched.isEmpty())
        assertTrue(bind.danglingRefs.isEmpty())
        assertEquals(listOf("3"), bind.orphanEntries)
    }

    /** 正常：半角圆括注按「按」类关键字摘出。 */
    @Test
    fun halfWidthParenthesisNoteRecognized() {
        val report = GlossParser.parseInline("前文(按：原文作某)后文")
        assertEquals("前文后文", report.body)
        assertEquals("按", report.inlineNotes.first().keyword)
        assertEquals("原文作某", report.inlineNotes.first().text)
    }

    /** 正常：「译注」长关键字优先于「注」命中，残文保留。 */
    @Test
    fun translationNoteKeywordRecognized() {
        val report = GlossParser.parseInline("（译注：同前）")
        assertEquals(1, report.inlineNotes.size)
        assertEquals("译注", report.inlineNotes.first().keyword)
        assertEquals("同前", report.inlineNotes.first().text)
    }

    /** 推定：全角方括注号 ［2］ 摘出归一直方。 */
    @Test
    fun fullWidthSquareRefRecognized() {
        val report = GlossParser.parseInline("正文［2］后")
        assertEquals("正文后", report.body)
        assertEquals("2", report.refs.first().id)
    }

    /** 非法：空串判非法，净正文为空、清单为空。 */
    @Test
    fun blankInputInvalid() {
        val report = GlossParser.parseInline("")
        assertTrue(report.invalid)
        assertEquals(GlossMark2.INVALID, report.mark)
        assertEquals("", report.body)
        assertTrue(report.inlineNotes.isEmpty())
        assertTrue(report.refs.isEmpty())
    }

    /** 边界：无注记的平白正文原样通过，标记 PLAIN。 */
    @Test
    fun plainBodyNoMarkers() {
        val report = GlossParser.parseInline("一段平白正文")
        assertEquals("一段平白正文", report.body)
        assertTrue(report.inlineNotes.isEmpty())
        assertTrue(report.refs.isEmpty())
        assertEquals(GlossMark2.PLAIN, report.mark)
    }

    /** 统计：解析回执 / 条目 / 回填分项累计对账，空基线各项归零。 */
    @Test
    fun recorderAccumulatesAndEmptySnapshot() {
        val recorder = GlossStats2Recorder()
        recorder.report(GlossParser.parseInline("正文（注：x）[2]"))
        recorder.entry(GlossParser.parseEntryLine("1：注文"))
        recorder.bind(GlossParser.bind(listOf(GlossRef2("2", 0, "[2]")), emptyList()))
        val stats = recorder.snapshot()
        assertEquals(1, stats.rounds)
        assertEquals(1, stats.inlineNoteCount)
        assertEquals(1, stats.refCount)
        assertEquals(1, stats.entryCount)
        assertEquals(1, stats.danglingCount)
        assertEquals(0, stats.orphanCount)
        val empty = GlossStats2.Empty
        assertEquals(0, empty.rounds)
        assertEquals(0, empty.inlineNoteCount)
        assertEquals(0, empty.refCount)
    }
}
