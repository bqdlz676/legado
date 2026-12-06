package io.legado.app.core.importsdeepen

import io.legado.app.core.importsdeepen.meta.MetaExtractor
import io.legado.app.core.importsdeepen.meta.MetaNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [MetaExtractor] 元数据抽取单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：首尾行标签命中、同名候选取先出现、抓不到给「未知」兜底并留痕、
 * 空值按未命中、英文标签与成对引号清洗、先头后尾顺序。
 */
class MetaTest {

    /** 单行命中书名。 */
    @Test
    fun title_fromHeadLabel() {
        val r = MetaExtractor.extract(listOf("书名：红楼梦"), emptyList())
        assertEquals("红楼梦", r.title)
        assertFalse(r.titleUnknown)
        assertTrue(r.notes.contains(MetaNote.TITLE_FOUND))
    }

    /** 单行命中作者。 */
    @Test
    fun author_fromHeadLabel() {
        val r = MetaExtractor.extract(listOf("作者：曹雪芹"), emptyList())
        assertEquals("曹雪芹", r.author)
        assertFalse(r.authorUnknown)
    }

    /** 单行命中简介。 */
    @Test
    fun intro_fromHeadLabel() {
        val r = MetaExtractor.extract(listOf("简介：家族兴衰录"), emptyList())
        assertEquals("家族兴衰录", r.intro)
        assertFalse(r.introUnknown)
    }

    /** 同名候选两行：保留先出现的第一行。 */
    @Test
    fun duplicateTitle_picksFirst() {
        val r = MetaExtractor.extract(listOf("书名：第一版", "书名：第二版"), emptyList())
        assertEquals("第一版", r.title)
        assertTrue(r.notes.contains(MetaNote.TITLE_PICKED_FIRST))
    }

    /** 头部缺标签时，尾部行参与兜底抓取。 */
    @Test
    fun tailLine_fillsMissing() {
        val r = MetaExtractor.extract(emptyList(), listOf("标题：尾部书名"))
        assertEquals("尾部书名", r.title)
        assertTrue(r.notes.contains(MetaNote.TAIL_SCANNED))
    }

    /** 书名抓不到：字段兜底「未知」并打未知标记。 */
    @Test
    fun missingTitle_fallbackUnknown() {
        val r = MetaExtractor.extract(listOf("作者：曹雪芹"), emptyList())
        assertEquals(MetaResult_UNKNOWN, r.title)
        assertTrue(r.titleUnknown)
        assertTrue(r.notes.contains(MetaNote.TITLE_FALLBACK_UNKNOWN))
    }

    /** 作者抓不到：兜底「未知」。 */
    @Test
    fun missingAuthor_fallbackUnknown() {
        val r = MetaExtractor.extract(listOf("书名：红楼梦"), emptyList())
        assertEquals(MetaResult_UNKNOWN, r.author)
        assertTrue(r.authorUnknown)
    }

    /** 简介抓不到：兜底「未知」。 */
    @Test
    fun missingIntro_fallbackUnknown() {
        val r = MetaExtractor.extract(listOf("书名：红楼梦"), emptyList())
        assertEquals(MetaResult_UNKNOWN, r.intro)
        assertTrue(r.introUnknown)
    }

    /** 标签命中但取值为空：按未命中走兜底，并记空值留痕。 */
    @Test
    fun blankValue_fallsBackWithNote() {
        val r = MetaExtractor.extract(listOf("作者："), emptyList())
        assertTrue(r.authorUnknown)
        assertTrue(r.notes.contains(MetaNote.LABEL_BLANK_VALUE))
    }

    /** 英文标签 Author: 同样命中。 */
    @Test
    fun englishLabel_author() {
        val r = MetaExtractor.extract(listOf("Author: Cao Xueqin"), emptyList())
        assertEquals("Cao Xueqin", r.author)
    }

    /** 成对中文引号被清洗掉。 */
    @Test
    fun quotedValue_stripped() {
        val r = MetaExtractor.extract(listOf("书名：「红楼梦」"), emptyList())
        assertEquals("红楼梦", r.title)
    }

    /** 头与尾都有书名：头部先出现的优先。 */
    @Test
    fun head_precedesTail() {
        val r = MetaExtractor.extract(listOf("书名：头上"), listOf("书名：尾上"))
        assertEquals("头上", r.title)
    }

    /** 「著：」单字标签命中作者。 */
    @Test
    fun singleZhuLabel_author() {
        val r = MetaExtractor.extract(listOf("著：鲁迅"), emptyList())
        assertEquals("鲁迅", r.author)
    }

    /** 首尾皆空：三项全部兜底未知。 */
    @Test
    fun emptyLines_allUnknown() {
        val r = MetaExtractor.extract(emptyList(), emptyList())
        assertEquals(MetaResult_UNKNOWN, r.title)
        assertEquals(MetaResult_UNKNOWN, r.author)
        assertEquals(MetaResult_UNKNOWN, r.intro)
    }

    private companion object {
        // 直引兜底常量，避免测试自行复制裸串造成口径漂移。
        val MetaResult_UNKNOWN = io.legado.app.core.importsdeepen.meta.MetaResult.UNKNOWN
    }
}
