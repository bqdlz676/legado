package io.legado.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 代码分词 / 分段器单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：行注释、跨行块注释、双 / 单引号字符串、转义引号、数字与运算符、关键字整词边界、
 * 未闭合字符串、未闭合块注释、未知语言回落、空输入、超长拒绝、段覆盖完整性；
 * 断言全部落到具体种类、偏移或原因，不做非空类假断言。
 */
class CodeSegmenterTest {
    private fun fail(message: String): Nothing = throw AssertionError(message)

    private fun segmentsOf(result: SegmentResult): List<CodeSegment> = when (result) {
        is SegmentResult.Completed -> result.segments
        is SegmentResult.UnknownLanguage -> result.segments
        else -> fail("期望完成或回落结果，实际：$result")
    }

    private fun find(segments: List<CodeSegment>, kind: CodeSegmentKind): CodeSegment? =
        segments.firstOrNull { it.kind == kind }

    // ---------- 注释 ----------

    @Test
    fun `single line comment is segmented as comment`() {
        val result = CodeSegmenter.segment("kotlin", "// 一行注释\nval x = 1")

        val segments = segmentsOf(result)
        val comment = find(segments, CodeSegmentKind.COMMENT)
        requireNotNull(comment)
        assertEquals(0, comment.start)
        assertEquals("// 一行注释", comment.text)
        assertTrue(segments.any { it.kind == CodeSegmentKind.KEYWORD && it.text == "val" })
    }

    @Test
    fun `block comment spanning lines is one comment segment`() {
        val result = CodeSegmenter.segment("kotlin", "/* 第一行\n 第二行 */ val a = 0")

        val segments = segmentsOf(result)
        val comment = find(segments, CodeSegmentKind.COMMENT)
        requireNotNull(comment)
        assertTrue(comment.text.contains("\n"))
        assertEquals("/* 第一行\n 第二行 */", comment.text)
        assertTrue(comment.end < segments.last().end || segments.last().kind != CodeSegmentKind.COMMENT)
    }

    @Test
    fun `line comment does not swallow following line`() {
        val result = CodeSegmenter.segment("kotlin", "// 尾注释\nval x = 1")

        val segments = segmentsOf(result)
        val comment = find(segments, CodeSegmentKind.COMMENT)
        requireNotNull(comment)
        assertEquals("// 尾注释", comment.text)
        val newline = segments.first { it.start == comment.end }
        assertEquals("\n", newline.text)
        assertTrue(segments.any { it.kind == CodeSegmentKind.KEYWORD && it.text == "val" })
    }

    // ---------- 字符串 ----------

    @Test
    fun `double quoted string is segmented as string`() {
        val result = CodeSegmenter.segment("kotlin", "val s = \"hello\"")

        val segments = segmentsOf(result)
        val string = find(segments, CodeSegmentKind.STRING)
        requireNotNull(string)
        assertEquals("\"hello\"", string.text)
    }

    @Test
    fun `single quoted string is segmented as string`() {
        val result = CodeSegmenter.segment("kotlin", "val c = 'a'")

        val segments = segmentsOf(result)
        val string = find(segments, CodeSegmentKind.STRING)
        requireNotNull(string)
        assertEquals("'a'", string.text)
    }

    @Test
    fun `escaped quote does not close string early`() {
        val result = CodeSegmenter.segment("js", "\"say \\\"hi\\\"\"")

        val segments = segmentsOf(result)
        val string = find(segments, CodeSegmentKind.STRING)
        requireNotNull(string)
        assertEquals("\"say \\\"hi\\\"\"", string.text)
        assertEquals(12, string.length)
    }

    @Test
    fun `unclosed double quoted string fails with unclosed string`() {
        val result = CodeSegmenter.segment("kotlin", "\"abc 未闭合")

        assertTrue(result is SegmentResult.Failed)
        val failed = result as SegmentResult.Failed
        assertEquals(SegmentFailureReason.UNCLOSED_STRING, failed.reason)
        assertTrue(failed.detail.contains("未闭合"))
    }

    @Test
    fun `unclosed block comment fails with unclosed block comment`() {
        val result = CodeSegmenter.segment("kotlin", "/* 一直没有收尾")

        assertTrue(result is SegmentResult.Failed)
        val failed = result as SegmentResult.Failed
        assertEquals(SegmentFailureReason.UNCLOSED_BLOCK_COMMENT, failed.reason)
        assertTrue(failed.detail.contains("*/"))
    }

    // ---------- 数字与运算符 ----------

    @Test
    fun `decimal number and operators are segmented separately`() {
        val result = CodeSegmenter.segment("kotlin", "3.14 + 2")

        val segments = segmentsOf(result)
        val numbers = segments.filter { it.kind == CodeSegmentKind.NUMBER }
        assertEquals(2, numbers.size)
        assertEquals("3.14", numbers[0].text)
        assertEquals("2", numbers[1].text)
        val operators = segments.filter { it.kind == CodeSegmentKind.OPERATOR }
        assertEquals(1, operators.size)
        assertEquals("+", operators[0].text)
    }

    @Test
    fun `operator characters are segmented as operator`() {
        val result = CodeSegmenter.segment("kotlin", "a = b + c")

        val segments = segmentsOf(result)
        val operators = segments.filter { it.kind == CodeSegmentKind.OPERATOR }
        assertEquals(listOf("=", "+"), operators.map { it.text })
    }

    // ---------- 关键字边界 ----------

    @Test
    fun `keyword matches whole word only and prefix is not cut`() {
        val result = CodeSegmenter.segment("kotlin", "fun funx")

        val segments = segmentsOf(result)
        val keyword = find(segments, CodeSegmentKind.KEYWORD)
        requireNotNull(keyword)
        assertEquals("fun", keyword.text)
        val prefix = segments.first { it.text == "funx" }
        assertEquals(CodeSegmentKind.NORMAL, prefix.kind)
        assertFalse(segments.any { it.kind == CodeSegmentKind.KEYWORD && it.text == "funx" })
    }

    @Test
    fun `javascript alias normalizes and keyword recognized`() {
        val result = CodeSegmenter.segment("JavaScript", "function f() {}")

        assertTrue(result is SegmentResult.Completed)
        val completed = result as SegmentResult.Completed
        assertEquals("js", completed.language)
        assertTrue(completed.segments.any { it.kind == CodeSegmentKind.KEYWORD && it.text == "function" })
    }

    // ---------- 语言回落 ----------

    @Test
    fun `unknown language falls back to normal segments with reason`() {
        val result = CodeSegmenter.segment("ruby", "def foo")

        assertTrue(result is SegmentResult.UnknownLanguage)
        val unknown = result as SegmentResult.UnknownLanguage
        assertEquals("ruby", unknown.language)
        assertTrue(unknown.reason.contains("kotlin"))
        assertTrue(unknown.segments.all { it.kind == CodeSegmentKind.NORMAL })
        assertEquals("def foo", unknown.segments.single().text)
    }

    @Test
    fun `null language falls back to unknown language`() {
        val result = CodeSegmenter.segment(null, "x = 1")

        assertTrue(result is SegmentResult.UnknownLanguage)
        val unknown = result as SegmentResult.UnknownLanguage
        assertTrue(unknown.segments.all { it.kind == CodeSegmentKind.NORMAL })
        assertTrue(unknown.reason.isNotBlank())
    }

    @Test
    fun `json language still classifies strings and numbers`() {
        val result = CodeSegmenter.segment("json", "{\"a\": 1}")

        val segments = segmentsOf(result)
        assertTrue(segments.any { it.kind == CodeSegmentKind.STRING && it.text == "\"a\"" })
        assertTrue(segments.any { it.kind == CodeSegmentKind.NUMBER && it.text == "1" })
    }

    // ---------- 空输入与超长 ----------

    @Test
    fun `empty input completes with no segments`() {
        val result = CodeSegmenter.segment("kotlin", "")

        assertTrue(result is SegmentResult.Completed)
        assertTrue((result as SegmentResult.Completed).segments.isEmpty())
    }

    @Test
    fun `over length input is rejected too long with limit`() {
        val input = "x".repeat(CodeSegmenter.MAX_INPUT_CHARS + 1)

        val result = CodeSegmenter.segment("kotlin", input)

        assertTrue(result is SegmentResult.RejectedTooLong)
        val rejected = result as SegmentResult.RejectedTooLong
        assertEquals(CodeSegmenter.MAX_INPUT_CHARS + 1, rejected.length)
        assertEquals(CodeSegmenter.MAX_INPUT_CHARS, rejected.limit)
        assertTrue(rejected.reason.contains("超过分段上限"))
    }

    @Test
    fun `unknown language with empty input returns empty fallback`() {
        val result = CodeSegmenter.segment(null, "")

        assertTrue(result is SegmentResult.UnknownLanguage)
        assertTrue((result as SegmentResult.UnknownLanguage).segments.isEmpty())
    }

    // ---------- 覆盖完整性 ----------

    @Test
    fun `segments cover whole input with no gaps or overlap`() {
        val input = "// 备注\nval msg = \"hi\" + 3 /* 尾注 */"
        val result = CodeSegmenter.segment("kotlin", input)

        val segments = segmentsOf(result)
        assertEquals(0, segments.first().start)
        assertEquals(input.length, segments.last().end)

        segments.zipWithNext { a, b ->
            assertEquals(a.end, b.start)
            assertTrue(b.start >= a.start)
        }

        val total = segments.sumOf { it.length }
        assertEquals(input.length, total)

        segments.forEach { segment ->
            assertEquals(input.substring(segment.start, segment.end), segment.text)
        }
    }

    @Test
    fun `mixed sample produces expected kind sequence`() {
        val result = CodeSegmenter.segment("kotlin", "val n = 42 // 数字")

        val segments = segmentsOf(result)
        val kinds = segments.map { it.kind }
        assertTrue(kinds.contains(CodeSegmentKind.KEYWORD))
        assertTrue(kinds.contains(CodeSegmentKind.NUMBER))
        assertTrue(kinds.contains(CodeSegmentKind.COMMENT))
        assertEquals(CodeSegmentKind.KEYWORD, segments.first().kind)
        assertEquals("val", segments.first().text)
    }
}
