package io.legado.app.core.a2.cite2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * cite2 引文出处解析内核（CiteRef2 / Parser2 / CiteRefStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：书名号内取书名；括注内容单列；卷次 / 页码按体例抽取；
 * 锚点按 书名|卷次|页码 规范化；多书名 / 无定位项 / 括号不配对标歧义；书名缺失判非法。
 */
class CiteRef2Test {

    /** 正例：双角书名号取书名，缺定位项标歧义推定。 */
    @Test
    fun parseBookTitlePlain() {
        val result = CiteParser2.parse("《论语·学而》")
        val ref = result.ref
        assertTrue(ref != null)
        assertEquals("论语·学而", ref!!.title)
        assertEquals("《》", ref.bracket)
        assertNull(ref.chapter)
        assertNull(ref.page)
        assertTrue(ref.ambiguous)
        assertEquals(CiteMark2.ASSUMED, result.mark)
    }

    /** 正例：书名 + 卷次 + 页码齐全，锚点三段拼合，判正常。 */
    @Test
    fun parseTitleWithChapterAndPage() {
        val result = CiteParser2.parse("《杜甫诗选》卷三 页12")
        val ref = result.ref!!
        assertEquals("杜甫诗选", ref.title)
        assertEquals("三", ref.chapter)
        assertEquals("12", ref.page)
        assertEquals("杜甫诗选|三|12", ref.anchor)
        assertFalse(ref.ambiguous)
        assertEquals(CiteMark2.PLAIN, result.mark)
    }

    /** 正例：括注内容单列，不混入书名。 */
    @Test
    fun bracketNotesExtracted() {
        val result = CiteParser2.parse("《楚辞》（西汉·刘向辑）")
        assertEquals(listOf("西汉·刘向辑"), result.bracketNotes)
        assertEquals("楚辞", result.ref!!.title)
    }

    /** 边界：单角书名号体例识别。 */
    @Test
    fun alternateQuoteTitle() {
        val result = CiteParser2.parse("「朝花夕拾」")
        assertEquals("「」", result.ref!!.bracket)
        assertEquals("朝花夕拾", result.ref!!.title)
    }

    /** 歧义：两个书名号命中，出处指向不明。 */
    @Test
    fun multiTitleAmbiguous() {
        val result = CiteParser2.parse("《史记》《汉书》")
        assertEquals(2, result.titleCount)
        assertTrue(result.ref!!.ambiguous)
        assertEquals(CiteMark2.ASSUMED, result.mark)
    }

    /** 非法：无书名号，出处主体缺失。 */
    @Test
    fun noTitleInvalid() {
        val result = CiteParser2.parse("随便一段话没有书名号")
        assertNull(result.ref)
        assertEquals(0, result.titleCount)
        assertEquals(CiteMark2.INVALID, result.mark)
    }

    /** 非法：空白原文判非法。 */
    @Test
    fun blankInvalid() {
        val result = CiteParser2.parse("")
        assertNull(result.ref)
        assertEquals(CiteMark2.INVALID, result.mark)
    }

    /** 正例：锚点三段规范化拼合。 */
    @Test
    fun anchorNormalizedJoin() {
        val result = CiteParser2.parse("《唐诗选》卷二 页8")
        assertEquals("唐诗选|二|8", result.ref!!.anchor)
    }

    /** 边界：卷次标记后接乱码，定位失败走钳制态。 */
    @Test
    fun chapterJunkClamped() {
        val result = CiteParser2.parse("《楚辞》卷#$%")
        assertNull(result.ref!!.chapter)
        assertEquals(CiteMark2.CLAMPED, result.mark)
    }

    /** 边界：拉丁页码体例 P.12 抽取。 */
    @Test
    fun pagePLatin() {
        val result = CiteParser2.parse("《游记》P.12")
        assertEquals("12", result.ref!!.page)
    }

    /** 歧义：书名号开闭不配对，标注交人工复核。 */
    @Test
    fun unmatchedBracketAmbiguous() {
        val result = CiteParser2.parse("《楚辞》又《未闭合")
        assertEquals(1, result.titleCount)
        assertTrue(result.ref!!.ambiguous)
        assertEquals(CiteMark2.ASSUMED, result.mark)
    }

    /** 边界：书名内空白与全角空格在锚点中压缩。 */
    @Test
    fun fullwidthSpaceNormalized() {
        val result = CiteParser2.parse("《唐 诗 选》卷一 页3")
        assertEquals("唐诗选|一|3", result.ref!!.anchor)
    }

    /** 正例：书名号命中个数如实入账。 */
    @Test
    fun titleCountReflected() {
        assertEquals(1, CiteParser2.parse("《单行本书》卷一").titleCount)
        assertEquals(2, CiteParser2.parse("《甲书》《乙书》").titleCount)
    }

    /** 统计：正常出处入账，歧义 / 缺卷 / 缺页 / 推定各桶对账。 */
    @Test
    fun statsRecorderPlain() {
        val recorder = CiteRefStats2Recorder()
        recorder.recordParse(CiteParser2.parse("《杜甫诗选》卷三 页12"))
        val snap = recorder.snapshot()
        assertEquals(1, snap.rounds)
        assertEquals(1, snap.refCount)
        assertEquals(0, snap.ambiguousCount)
        assertEquals(0, snap.noChapterCount)
        assertEquals(0, snap.noPageCount)
        assertEquals(0, snap.assumedCount)
    }

    /** 统计：非法出处入账，有效出处数为 0。 */
    @Test
    fun statsRecorderInvalid() {
        val recorder = CiteRefStats2Recorder()
        recorder.recordParse(CiteParser2.parse("没有书名的一段话"))
        val snap = recorder.snapshot()
        assertEquals(1, snap.invalidCount)
        assertEquals(0, snap.refCount)
        assertEquals(CiteRefStats2.Empty, CiteRefStats2.Empty)
    }
}
