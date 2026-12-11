package io.legado.app.core.a2.share2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * share2 对照实现单测：覆盖正常 / 边界 / 非法三类输入，断言截取、折行与出处行口径。
 */
class Share2Test {

    // 正常：未超上限原样返回。
    @Test
    fun excerptWithinLimitReturnsOriginal() {
        assertEquals("高山流水", ShareText.excerpt("高山流水", 10))
    }

    // 正常：超长截断并补省略号。
    @Test
    fun excerptOverLimitTruncatesWithEllipsis() {
        val result = ShareText.excerpt("一二三四五六七八九十", 6)
        assertTrue(result.endsWith("…"))
        assertTrue(result.length <= 6)
    }

    // 非法：长度上限非正返回空串。
    @Test
    fun excerptNonPositiveLimitEmpty() {
        assertEquals("", ShareText.excerpt("正文", 0))
        assertEquals("", ShareText.excerpt("正文", -3))
    }

    // 边界：空文案返回空串。
    @Test
    fun excerptEmptyTextEmpty() {
        assertEquals("", ShareText.excerpt("   ", 8))
    }

    // 边界：上限极小，只保留省略号兜底。
    @Test
    fun excerptTinyLimitEllipsisOnly() {
        val result = ShareText.excerpt("正文内容", 1)
        assertTrue(result.isEmpty() || result.endsWith("…"))
    }

    // 正常：按宽度折行，整词优先断开。
    @Test
    fun wrapLinesBreaksOnWhitespace() {
        val lines = ShareText.wrapLines("the quick brown fox", 10)
        assertTrue(lines.size >= 2)
        lines.forEach { assertTrue(it.length <= 10) }
    }

    // 边界：单词超宽时按字符硬断，每行不超宽。
    @Test
    fun wrapLinesHardBreaksLongWord() {
        val lines = ShareText.wrapLines("supercalifragilistic", 8)
        assertTrue(lines.size >= 2)
        lines.forEach { assertTrue(it.length <= 8) }
    }

    // 非法：宽度非正返回空列表。
    @Test
    fun wrapLinesNonPositiveWidthEmpty() {
        assertTrue(ShareText.wrapLines("正文", 0).isEmpty())
    }

    // 正常：多段拼接跳过空段，段间空一行。
    @Test
    fun joinParagraphsSkipsBlank() {
        val text = ShareText.joinParagraphs(listOf("第一段", "", "  ", "第二段"))
        assertEquals("第一段\n\n第二段", text)
    }

    // 正常：出处行按序拼接非空字段。
    @Test
    fun assembleJoinsNonBlankParts() {
        assertEquals("论语 · 孔子 · 古籍", ShareAttribution.assemble("论语", "孔子", "古籍"))
    }

    // 边界：空字段跳过，不留空分隔槽。
    @Test
    fun assembleSkipsBlankParts() {
        assertEquals("论语 · 古籍", ShareAttribution.assemble("论语", "  ", "古籍"))
    }

    // 边界：全空字段返回空串。
    @Test
    fun assembleAllBlankEmpty() {
        assertEquals("", ShareAttribution.assemble(" ", "", "  "))
    }

    // 正常：带链接出处行末位补链接；链接为空不占位。
    @Test
    fun assembleWithUrlAppendsLink() {
        assertEquals("论语 · https://example.com", ShareAttribution.assembleWithUrl("论语", "", "", "https://example.com"))
        assertEquals("论语", ShareAttribution.assembleWithUrl("论语", "", "", "  "))
    }

    // 正常：字段拆分、链接识别、书名号包裹与协议判定。
    @Test
    fun attributionPartsAndUrl() {
        assertEquals(listOf("论语", "古籍"), ShareAttribution.parts("论语", "  ", "古籍"))
        assertTrue(ShareAttribution.isUrl("https://example.com"))
        assertEquals("https", ShareAttribution.protocolOf("https://example.com"))
        assertEquals("unknown", ShareAttribution.protocolOf("example.com"))
        assertEquals("《论语》 · 古籍", ShareAttribution.bracketedTitle("论语", "", "古籍"))
        assertTrue(ShareAttribution.hasAnyPart("论语", "", ""))
        assertTrue(!ShareAttribution.hasAnyPart(" ", "", ""))
    }

    // 正常：记录仪截取截断与出处拼装分别累计；空基线归零。
    @Test
    fun statsRecorderTracksShares() {
        val recorder = ShareStatsRecorder()
        recorder.recordExcerpt(true, 4, empty = false, resultLength = 6)
        recorder.recordAttribution("论语 · 古籍")
        recorder.recordAttribution("")
        val snap = recorder.snapshot()
        assertEquals(1, snap.shares)
        assertEquals(1, snap.excerptsTrimmed)
        assertEquals(1, snap.sizeClamped)
        assertEquals(2, snap.attributionAssembled)
        assertEquals(1, snap.emptyAttributions)
        assertEquals(ShareStatsSnapshot.EMPTY.shares, 0)
    }
}
