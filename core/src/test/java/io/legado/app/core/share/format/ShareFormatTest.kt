package io.legado.app.core.share.format

import io.legado.app.core.share.content.ShareContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TextFormat] / [GridFormat] / [LongImageFormat] / [FormatGuard] 单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：首行缩进与段间空行、出处落款位置、九宫格段数配额与余数
 * 靠前格、长图分段边界与最少行数、空内容拒绝、超长截断留痕；改坏对应规则即用例转红。
 */
class ShareFormatTest {

    /** 夹具快捷构造内容；默认无标题 / 出处 / 落款，便于逐条覆盖排版规则。 */
    private fun content(
        paragraphs: List<String>,
        title: String = "",
        cite: String = "",
        signature: String = "",
    ): ShareContent = ShareContent(
        title = title,
        paragraphs = paragraphs,
        cite = cite,
        signature = signature,
    )

    @Test
    fun `纯文本标题居首 正文段首行缩进两个全角空格`() {
        val text = TextFormat.format(content(listOf("第一段", "第二段"), title = "读书笔记"))
        val lines = text.split("\n\n")
        assertEquals("读书笔记", lines.first())
        assertTrue(lines[1].startsWith("　　"))
        assertTrue(lines[2].startsWith("　　"))
    }

    @Test
    fun `纯文本段间一个空行 空白段跳过不出空行`() {
        val text = TextFormat.format(content(listOf("甲", "   ", "乙")))
        assertTrue(text.contains("甲\n\n　　乙"))
        assertEquals(2, text.split("\n\n").size)
    }

    @Test
    fun `出处行带破折号前缀 落款在全文最后一行`() {
        val text = TextFormat.format(
            content(listOf("正文"), cite = "《红楼梦》 · 第三回", signature = "落文读者"),
        )
        val lines = text.split("\n\n")
        assertTrue(lines[1].startsWith("—— 《红楼梦》"))
        assertEquals("落文读者", lines.last())
    }

    @Test
    fun `九宫格段落数少于格数 多余格位为空串`() {
        val cells = GridFormat.split(listOf("甲", "乙", "丙"))
        assertEquals(GridFormat.GRID_CELLS, cells.size)
        assertEquals("甲", cells[0].text)
        assertEquals("乙", cells[1].text)
        assertEquals("丙", cells[2].text)
        assertTrue(cells[3].text.isEmpty())
        assertEquals(0, cells[3].charCount)
    }

    @Test
    fun `九宫格段数超格数 余数段靠前格确定性分配`() {
        val paragraphs = (1..10).map { "段$it" }
        val cells = GridFormat.split(paragraphs, maxCharsPerCell = 200)
        assertEquals(2, cells[0].text.split("\n").size)
        for (slot in 1 until cells.size) {
            assertEquals(1, cells[slot].text.split("\n").size)
        }
    }

    @Test
    fun `九宫格每格字数不超预算 超预算单段硬切留痕`() {
        val longPara = "一二三四五六七八九十"
        val cells = GridFormat.split(listOf(longPara, "短"), maxCharsPerCell = 6)
        assertTrue(cells.first().charCount <= 6)
        assertTrue(cells.first().text.contains("…"))
    }

    @Test
    fun `长图分段每屏字数不超上限`() {
        val paragraphs = (1..8).map { "第${it}段正文" }
        val segments = LongImageFormat.segment(paragraphs, maxCharsPerSegment = 12, minLinesPerSegment = 1)
        segments.forEach { segment ->
            assertTrue(segment.charCount <= 12)
        }
        assertTrue(segments.size >= 2)
    }

    @Test
    fun `长图内容充足时每屏满足最少行数`() {
        val paragraphs = (1..10).map { "甲乙" }
        val segments = LongImageFormat.segment(paragraphs, maxCharsPerSegment = 12, minLinesPerSegment = 3)
        assertTrue(segments.first().lines.size >= 3)
        assertTrue(segments.size >= 2)
    }

    @Test
    fun `长图单段超上限硬切成多屏 切口留省略号`() {
        val segments = LongImageFormat.segment(
            listOf("一二三四五六七八九十一二三四五六七八九十"),
            maxCharsPerSegment = 10,
            minLinesPerSegment = 1,
        )
        assertTrue(segments.size >= 2)
        assertTrue(segments.first().textOrLines().contains("…"))
    }

    @Test
    fun `格式闸空内容拒绝 不产可导出内容`() {
        val outcome = FormatGuard.check(content(emptyList()))
        assertTrue(outcome is FormatGuard.GuardOutcome.EmptyRejected)
        assertTrue((outcome as FormatGuard.GuardOutcome.EmptyRejected).reason.isNotBlank())
    }

    @Test
    fun `格式闸超长截断 原文字数留痕 切口补省略号`() {
        val paragraphs = listOf("甲".repeat(25))
        val outcome = FormatGuard.check(content(paragraphs), minChars = 1, maxChars = 10)
        assertTrue(outcome is FormatGuard.GuardOutcome.OverLimit)
        val over = outcome as FormatGuard.GuardOutcome.OverLimit
        assertEquals(25, over.originalChars)
        assertTrue(over.content.charCount <= 10)
        assertTrue(over.content.paragraphs.first().contains("…"))
        assertTrue(over.reason.contains("25"))
    }

    @Test
    fun `格式闸字数在上下限内原样通过`() {
        val content = content(listOf("正常正文段落"))
        val outcome = FormatGuard.check(content)
        assertTrue(outcome is FormatGuard.GuardOutcome.Pass)
        assertEquals(content, (outcome as FormatGuard.GuardOutcome.Pass).content)
    }

    @Test
    fun `格式闸上限低于下限判配置非法拒绝`() {
        val outcome = FormatGuard.check(content(listOf("甲")), minChars = 10, maxChars = 3)
        assertTrue(outcome is FormatGuard.GuardOutcome.EmptyRejected)
    }

    private fun LongImageFormat.LongSegment.textOrLines(): String = lines.joinToString("\n")
}
