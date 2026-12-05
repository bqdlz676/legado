package io.legado.app.core.a2.footnote2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * footnote2 四件（Model / FootnoteRules2 / FootnoteCore2 / FootnoteStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：[1] / ① / * 三类标记识别；注区标题词或首条目行起区；
 * 编号类按 id 配对、星号按序配对；双向失配留痕；全角星推定标 ASSUMED；未闭合判 INVALID。
 */
class Footnote2Test {

    /** 正例：方括号编号 [1] 抽取，编号、类别、行号、下标精确对账。 */
    @Test
    fun bracketRef() {
        val refs = FootnoteCore2.scanBody("见[1]所载。", 1)
        assertEquals(1, refs.size)
        val r = refs[0]
        assertEquals(1, r.id)
        assertEquals(NoteKind2.BRACKET, r.kind)
        assertEquals(1, r.line)
        assertEquals(1, r.at)
        assertEquals(NoteMark2.PLAIN, r.mark)
    }

    /** 正例：圈码 ① 抽取为 CIRCLED，编号 1。 */
    @Test
    fun circledRef() {
        val refs = FootnoteCore2.scanBody("见①所载", 1)
        assertEquals(1, refs.size)
        assertEquals(1, refs[0].id)
        assertEquals(NoteKind2.CIRCLED, refs[0].kind)
    }

    /** 正例：半角星号 * 抽取为 STAR，记 PLAIN。 */
    @Test
    fun starRef() {
        val refs = FootnoteCore2.scanBody("见*所载", 1)
        assertEquals(1, refs.size)
        assertEquals(NoteKind2.STAR, refs[0].kind)
        assertEquals(NoteMark2.PLAIN, refs[0].mark)
    }

    /** 正例：注区条目 [1] 解析，注文剥除标记后精确对账。 */
    @Test
    fun entryParse() {
        val entry = FootnoteCore2.parseEntry("[1] 文选卷十六", 1)
        assertEquals(1, entry?.id)
        assertEquals(NoteKind2.BRACKET, entry?.kind)
        assertEquals("文选卷十六", entry?.text)
    }

    /** 正例：正文 [1] 与注区 [1] 配对，双方行号精确对账。 */
    @Test
    fun pairMatch() {
        val doc = FootnoteCore2.scan(listOf("见[1]所载。", "注释", "[1] 文选。"))
        assertEquals(1, doc.pairs.size)
        val p = doc.pairs[0]
        assertEquals(1, p.refLine)
        assertEquals(3, p.entryLine)
        assertEquals(1, p.id)
    }

    /** 边界：标题词「注释」所在行即注区起始，0 基下标对账。 */
    @Test
    fun areaStartHeading() {
        val doc = FootnoteCore2.scan(listOf("正文", "注释", "[1] 注。"))
        assertEquals(1, doc.areaStart)
    }

    /** 边界：一行多个方括号标记，按出现顺序编号递增。 */
    @Test
    fun multipleRefsOneLine() {
        val refs = FootnoteCore2.scanBody("[1][2]", 1)
        assertEquals(2, refs.size)
        assertEquals(1, refs[0].id)
        assertEquals(2, refs[1].id)
    }

    /** 边界：圈码 ⑳ 解析为编号 20。 */
    @Test
    fun circledTwenty() {
        val refs = FootnoteCore2.scanBody("⑳", 1)
        assertEquals(20, refs[0].id)
        assertEquals(NoteKind2.CIRCLED, refs[0].kind)
    }

    /** 推定：全角星 ＊ 归一接受，标 ASSUMED。 */
    @Test
    fun fullwidthStarAssumed() {
        val refs = FootnoteCore2.scanBody("＊", 1)
        assertEquals(NoteMark2.ASSUMED, refs[0].mark)
    }

    /** 边界：星号按类别内顺序配对，正文两星 ↔ 条目两星。 */
    @Test
    fun starOrderPair() {
        val doc = FootnoteCore2.scan(listOf("首句*次句*", "* 注一", "* 注二"))
        assertEquals(2, doc.pairs.size)
        assertEquals(0, doc.mismatches.size)
    }

    /** 边界：圈码条目 ① 解析为 CIRCLED 条目。 */
    @Test
    fun circledEntry() {
        val entry = FootnoteCore2.parseEntry("① 圈注", 1)
        assertEquals(1, entry?.id)
        assertEquals(NoteKind2.CIRCLED, entry?.kind)
        assertEquals("圈注", entry?.text)
    }

    /** 失配：正文 [2] 无对应条目，记 ORPHAN_REF 留痕。 */
    @Test
    fun orphanRef() {
        val doc = FootnoteCore2.scan(listOf("见[2]。", "注释", "[1] 注。"))
        assertTrue(doc.mismatches.any { it.kind == NoteKind2.BRACKET && it.raw == "[2]" })
    }

    /** 失配：注区 [3] 无对应正文标记，记 ORPHAN_ENTRY 留痕。 */
    @Test
    fun orphanEntry() {
        val doc = FootnoteCore2.scan(listOf("见[1]。", "[3] 注。"))
        assertTrue(doc.mismatches.any { it.raw == "[3]" })
    }

    /** 非法：未闭合 [1 判 INVALID。 */
    @Test
    fun unclosedBracket() {
        val refs = FootnoteCore2.scanBody("[1", 1)
        assertEquals(1, refs.size)
        assertEquals(NoteMark2.INVALID, refs[0].mark)
    }

    /** 统计：配对画像分项对账；Empty 基线各项归零。 */
    @Test
    fun statsRecorder() {
        val doc = FootnoteCore2.scan(listOf("见[1]所载。", "注释", "[1] 文选。"))
        val recorder = FootnoteStats2Recorder()
        recorder.recordDoc(doc)
        val s = recorder.snapshot()
        assertEquals(1, s.documents)
        assertEquals(1, s.refCount)
        assertEquals(1, s.entryCount)
        assertEquals(1, s.pairCount)
        assertEquals(0, s.mismatchCount)
        assertEquals(1, s.areaDetectedCount)
        assertEquals(0, FootnoteStats2.Empty.refCount)
        assertEquals(0, FootnoteStats2.Empty.pairCount)
    }
}
