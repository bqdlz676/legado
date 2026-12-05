package io.legado.app.core.a2.bib2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * bib2 三件（BibParser2 / BibNormalize2 / Bib2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：句点前为责任者、方括号为文献类型、逗号分出版段、
 * 冒号分出版地与出版者；年取四位数字，页码取末冒号后数字段；题名缺失判 INVALID，
 * 其余槽位缺只标注不废串；全角标点混排钳制后成功标 CLAMPED。
 */
class Bib2Test {

    // —— 正例 ——

    /** 正例：专著全项规范著录，PLAIN，缺项清单为空。 */
    @Test
    fun monographFullPlain() {
        val recorder = Bib2Stats2Recorder()
        val r = BibParser2.parse("鲁迅. 呐喊[M]. 北京: 人民文学出版社, 1956: 12-15.")
        recorder.record(r.mark, r.missing.size)
        assertEquals(listOf("鲁迅"), r.authors)
        assertEquals("呐喊", r.title)
        assertEquals("M", r.docType)
        assertEquals("北京", r.place)
        assertEquals("人民文学出版社", r.publisher)
        assertEquals("1956", r.year)
        assertEquals("12-15", r.pages)
        assertEquals(emptyList<BibMissing2>(), r.missing)
        assertEquals(BibMark2.PLAIN, r.mark)
        assertEquals(0, recorder.snapshot().missingFieldCount)
    }

    /** 正例：期刊论文双责任者，逗号分隔责任者。 */
    @Test
    fun journalArticleTwoAuthors() {
        val r = BibParser2.parse("张三, 李四. 论红楼梦叙事[J]. 北京: 文学遗产, 2020: 45-52.")
        assertEquals(listOf("张三", "李四"), r.authors)
        assertEquals("论红楼梦叙事", r.title)
        assertEquals("J", r.docType)
        assertEquals("文学遗产", r.publisher)
        assertEquals("2020", r.year)
        assertEquals("45-52", r.pages)
    }

    /** 正例：文献类型中文别名归一为字母码。 */
    @Test
    fun docTypeChineseAlias() {
        val r = BibParser2.parse("王五. 现代诗集[专著]. 上海: 上海文艺出版社, 2018: 33.")
        assertEquals("M", r.docType)
        assertEquals(BibMark2.PLAIN, r.mark)
    }

    /** 正例：分号分隔多责任者。 */
    @Test
    fun semicolonAuthors() {
        val r = BibParser2.parse("赵六; 钱七. 古典文论[C]. 南京: 南京大学出版社, 2011: 88-90.")
        assertEquals(listOf("赵六", "钱七"), r.authors)
        assertEquals("C", r.docType)
    }

    /** 正例：责任者末尾角色后缀剥离。 */
    @Test
    fun roleSuffixStripped() {
        val r = BibParser2.parse("鲁迅 著. 野草[M]. 北京: 人文书店, 1927: 10.")
        assertEquals(listOf("鲁迅"), r.authors)
    }

    /** 正例：类型别名辅助件回查，单字母大写、未知名落空。 */
    @Test
    fun normalizeDocTypeHelper() {
        assertEquals("J", BibNormalize2.normalizeDocType("期刊"))
        assertEquals("M", BibNormalize2.normalizeDocType("m"))
        assertNull(BibNormalize2.normalizeDocType("@@@"))
    }

    /** 正例：多责任者切分辅助件兼容分号与逗号。 */
    @Test
    fun splitAuthorsHelper() {
        assertEquals(listOf("张三", "李四", "王五"), BibNormalize2.splitAuthors("张三; 李四，王五"))
    }

    // —— 边界 ——

    /** 边界：缺年与页码，主项齐全标 ASSUMED，缺项逐条标注。 */
    @Test
    fun missingYearAndPagesAssumed() {
        val recorder = Bib2Stats2Recorder()
        val r = BibParser2.parse("余华. 活着[M]. 北京: 作家出版社.")
        recorder.record(r.mark, r.missing.size)
        assertEquals("活着", r.title)
        assertNull(r.year)
        assertNull(r.pages)
        assertEquals(BibMark2.ASSUMED, r.mark)
        assertEquals(true, r.missing.contains(BibMissing2.YEAR))
        assertEquals(true, r.missing.contains(BibMissing2.PAGES))
        assertEquals(1, recorder.snapshot().assumedCount)
    }

    /** 边界：全角句号与全角冒号混排，钳制归一后解析成功，标 CLAMPED。 */
    @Test
    fun fullWidthPunctuationClamped() {
        val recorder = Bib2Stats2Recorder()
        val r = BibParser2.parse("鲁迅．野草[M]：北京：人文书店，1938：20.")
        recorder.record(r.mark, r.missing.size)
        assertEquals(BibMark2.CLAMPED, r.mark)
        assertEquals("野草", r.title)
        assertEquals("北京", r.place)
        assertEquals("1938", r.year)
        assertEquals("20", r.pages)
        assertEquals(1, recorder.snapshot().clampedCount)
    }

    /** 边界：未标文献类型，缺 DOCTYPE，主项齐全标 ASSUMED。 */
    @Test
    fun missingDocTypeAssumed() {
        val r = BibParser2.parse("巴金. 家. 上海: 开明书店, 1933: 5.")
        assertNull(r.docType)
        assertEquals(true, r.missing.contains(BibMissing2.DOCTYPE))
        assertEquals(BibMark2.ASSUMED, r.mark)
    }

    /** 边界：出版年抽提辅助件命中四位数字。 */
    @Test
    fun extractYearHelper() {
        assertEquals("1999", BibNormalize2.extractYear("出版于 1999 年"))
        assertNull(BibNormalize2.extractYear("无年份"))
    }

    /** 边界：缺责任者但题名在，标 ASSUMED 并标注 AUTHOR。 */
    @Test
    fun missingAuthorAssumed() {
        val r = BibParser2.parse(". 无名文稿[M]. 上海: 书局, 2001: 3.")
        assertEquals(emptyList<String>(), r.authors)
        assertEquals(true, r.missing.contains(BibMissing2.AUTHOR))
        assertEquals(BibMark2.ASSUMED, r.mark)
    }

    // —— 非法 ——

    /** 非法：空串，INVALID，七项缺全列。 */
    @Test
    fun emptyInputInvalid() {
        val recorder = Bib2Stats2Recorder()
        val r = BibParser2.parse("   ")
        recorder.record(r.mark, r.missing.size)
        assertEquals(BibMark2.INVALID, r.mark)
        assertEquals(7, r.missing.size)
        assertEquals(1, recorder.snapshot().invalidCount)
    }

    /** 非法：题名缺失，整串不可著录，标 INVALID 并标注 TITLE。 */
    @Test
    fun missingTitleInvalid() {
        val r = BibParser2.parse("[M]. 北京: 某出版社, 2020.")
        assertNull(r.title)
        assertEquals(true, r.missing.contains(BibMissing2.TITLE))
        assertEquals(BibMark2.INVALID, r.mark)
    }

    /** 非法：仅标点无内容，题名缺失判 INVALID。 */
    @Test
    fun garbageInputInvalid() {
        val r = BibParser2.parse(" . . ")
        assertEquals(BibMark2.INVALID, r.mark)
        assertNull(r.title)
    }
}
