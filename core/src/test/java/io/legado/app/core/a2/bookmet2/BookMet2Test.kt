package io.legado.app.core.a2.bookmet2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * bookmet2 三件（MetaCleaner2 / Model / BookMetStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：书名剥成对括号 / 引号；作者剥前缀与角色后缀；卷序识别
 * 中文章序、Vol.阿拉伯、上中下；置信度 HIGH / MEDIUM / LOW / NONE 与三态标记正交；
 * 统计快照三态分桶对账。
 */
class BookMet2Test {

    /** 正例：仅首尾空白，清洗值逐字一致，HIGH / PLAIN。 */
    @Test
    fun cleanTitlePlain() {
        val r = MetaCleaner2.cleanTitle("  红楼梦  ")
        assertEquals("红楼梦", r.title)
        assertEquals(Confidence2.HIGH, r.confidence)
        assertEquals(Mark2.PLAIN, r.mark)
    }

    /** 正例：剥一层书名号，记 LOW。 */
    @Test
    fun cleanTitleStripsWrappers() {
        val r = MetaCleaner2.cleanTitle("《红楼梦》")
        assertEquals("红楼梦", r.title)
        assertEquals(Confidence2.LOW, r.confidence)
        assertEquals(Mark2.PLAIN, r.mark)
    }

    /** 边界：内部多空白折叠为单空格，记 MEDIUM。 */
    @Test
    fun cleanTitleCollapsesWhitespace() {
        val r = MetaCleaner2.cleanTitle("红  楼   梦")
        assertEquals("红 楼 梦", r.title)
        assertEquals(Confidence2.MEDIUM, r.confidence)
    }

    /** 非法收口：null 与空白书名判 INVALID / NONE，清洗值为空串。 */
    @Test
    fun cleanTitleBlankInvalid() {
        val nullR = MetaCleaner2.cleanTitle(null)
        assertEquals("", nullR.title)
        assertEquals(Mark2.INVALID, nullR.mark)
        assertEquals(Confidence2.NONE, nullR.confidence)
        val blankR = MetaCleaner2.cleanTitle("")
        assertEquals(Mark2.INVALID, blankR.mark)
    }

    /** 正例：作者名无前后缀，逐字一致，HIGH。 */
    @Test
    fun cleanAuthorPlain() {
        val r = MetaCleaner2.cleanAuthor("曹雪芹")
        assertEquals("曹雪芹", r.author)
        assertNull(r.strippedSuffix)
        assertEquals(Confidence2.HIGH, r.confidence)
    }

    /** 正例：剥离单字后缀「著」。 */
    @Test
    fun cleanAuthorStripsZhuSuffix() {
        val r = MetaCleaner2.cleanAuthor("曹雪芹 著")
        assertEquals("曹雪芹", r.author)
        assertEquals("著", r.strippedSuffix)
        assertEquals(Confidence2.MEDIUM, r.confidence)
    }

    /** 正例：长后缀「主编」优先于「编」剥离。 */
    @Test
    fun cleanAuthorStripsEditorSuffix() {
        val r = MetaCleaner2.cleanAuthor("鲁迅 主编")
        assertEquals("鲁迅", r.author)
        assertEquals("主编", r.strippedSuffix)
    }

    /** 边界：剥「作者：」前缀。 */
    @Test
    fun cleanAuthorStripsPrefix() {
        val r = MetaCleaner2.cleanAuthor("作者：莫言")
        assertEquals("莫言", r.author)
        assertEquals(Confidence2.MEDIUM, r.confidence)
    }

    /** 正例：多作者拆分后回连，后缀从首段口径留痕。 */
    @Test
    fun cleanAuthorMultipleSplit() {
        val r = MetaCleaner2.cleanAuthor("甲、乙 著")
        assertEquals("甲、乙", r.author)
        assertEquals("著", r.strippedSuffix)
    }

    /** 非法收口：null / 空白作者判 INVALID / NONE，后缀留 null。 */
    @Test
    fun cleanAuthorBlankInvalid() {
        val r = MetaCleaner2.cleanAuthor(null)
        assertEquals("", r.author)
        assertNull(r.strippedSuffix)
        assertEquals(Mark2.INVALID, r.mark)
        assertEquals(Confidence2.NONE, r.confidence)
    }

    /** 正例：中文卷序「第三部」解析出系列名与卷号 3。 */
    @Test
    fun parseVolumeChineseChapter() {
        val r = MetaCleaner2.parseVolume("三体·第三部")
        assertEquals("三体", r.series)
        assertEquals(3, r.volume)
        assertEquals("第三部", r.volumeLabel)
        assertEquals(Mark2.PLAIN, r.mark)
        assertEquals(Confidence2.MEDIUM, r.confidence)
    }

    /** 正例：英文 Vol.2 解析出卷号 2。 */
    @Test
    fun parseVolumeVolArabic() {
        val r = MetaCleaner2.parseVolume("指环王 Vol.2")
        assertEquals("指环王", r.series)
        assertEquals(2, r.volume)
        assertEquals("Vol.2", r.volumeLabel)
    }

    /** 边界：「上」归卷 1，标签保留原文。 */
    @Test
    fun parseVolumeShangXia() {
        val r = MetaCleaner2.parseVolume("射雕英雄传 上")
        assertEquals("射雕英雄传", r.series)
        assertEquals(1, r.volume)
        assertEquals("上", r.volumeLabel)
    }

    /** 非法收口推定：无卷序标记按单行本推定，ASSUMED / LOW，卷号为 null。 */
    @Test
    fun parseVolumeNoMarkerAssumed() {
        val r = MetaCleaner2.parseVolume("平凡的世界")
        assertEquals("平凡的世界", r.series)
        assertNull(r.volume)
        assertNull(r.volumeLabel)
        assertEquals(Mark2.ASSUMED, r.mark)
        assertEquals(Confidence2.LOW, r.confidence)
    }

    /** 置信四档对账；统计快照三态分桶。 */
    @Test
    fun assessFieldLevelsAndSnapshot() {
        assertEquals(Confidence2.HIGH, MetaCleaner2.assessField("红楼梦", "红楼梦").confidence)
        assertEquals(Confidence2.MEDIUM, MetaCleaner2.assessField("  红楼 ", "红楼").confidence)
        val low = MetaCleaner2.assessField("废稿", "")
        assertEquals(Confidence2.LOW, low.confidence)
        assertEquals(Mark2.ASSUMED, low.mark)
        val none = MetaCleaner2.assessField("", "")
        assertEquals(Confidence2.NONE, none.confidence)
        assertEquals(Mark2.INVALID, none.mark)

        val recorder = BookMetStats2Recorder()
        recorder.recordTitle(MetaCleaner2.cleanTitle(null))
        recorder.recordVolume(MetaCleaner2.parseVolume("平凡的世界"))
        recorder.recordField(none)
        val snap = recorder.snapshot()
        assertEquals(1, snap.titleCount)
        assertEquals(1, snap.volumeCount)
        assertEquals(1, snap.fieldCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(2, snap.invalidCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(BookMetStats2.Empty.authorCount, 0)
    }
}
