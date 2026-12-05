package io.legado.app.ui.replace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReplaceImportValidator] 与 [ReplaceImportState] 导入格式校验状态机单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：单行有效 / 多行有效 / 注释跳过 / 空白行跳过 / 缺匹配串失败带行号 / 缺替换串失败带行号 /
 * 正则不可编译失败带行号 / 重复规则去重计数 / 部分失败混合 / 空文件拒绝 / 行数超上限拒绝 / 全失败 /
 * 行号升序稳定 / 幂等 / 标志位非法 / 大文件抽样 / 字面标志绕过正则编译 / 规则数超上限 / 仅注释文件拒绝 /
 * 重置基线 / 显式正则标志 / 段数过多；每个 sealed 分支与每条失败 / 拒绝原因码至少一条断言。
 * 本件不跑编译，红绿只认云端 CI；断言均为可失败断言，禁 `assertTrue(true)` 式空转。
 */
class ReplaceImportValidatorTest {

    private fun validate(text: String): ReplaceImportState =
        ReplaceImportValidator.validate(text)

    @Test
    fun `single valid rule reaches complete with one entry`() {
        val state = validate("foo|bar")

        assertTrue(state is ReplaceImportState.ImportedComplete)
        val complete = state as ReplaceImportState.ImportedComplete
        assertEquals(1, complete.validCount)
        assertEquals(0, complete.dedupCount)
        val entry = complete.valid.single()
        assertEquals("foo", entry.pattern)
        assertEquals("bar", entry.replacement)
        assertTrue(entry.isRegex)
        assertEquals(1, entry.lineNumber)
        assertEquals("foo", entry.name)
    }

    @Test
    fun `multiple valid rules preserve input line order`() {
        val state = validate("foo|bar\nabc|xyz")

        assertTrue(state is ReplaceImportState.ImportedComplete)
        val complete = state as ReplaceImportState.ImportedComplete
        assertEquals(2, complete.validCount)
        assertEquals(listOf(1, 2), complete.valid.map { it.lineNumber })
        assertEquals(listOf("foo", "abc"), complete.valid.map { it.pattern })
    }

    @Test
    fun `comment lines are skipped and not counted as failures`() {
        val state = validate("# 这是一行注释\nfoo|bar")

        assertTrue(state is ReplaceImportState.ImportedComplete)
        val complete = state as ReplaceImportState.ImportedComplete
        assertEquals(1, complete.validCount)
        assertEquals(0, complete.dedupCount)
    }

    @Test
    fun `blank lines are skipped`() {
        val state = validate("\n   \nfoo|bar\n\t\n")

        assertTrue(state is ReplaceImportState.ImportedComplete)
        val complete = state as ReplaceImportState.ImportedComplete
        assertEquals(1, complete.validCount)
        assertEquals(3, complete.valid.single().lineNumber)
    }

    @Test
    fun `missing pattern fails with line number`() {
        val state = validate("# 注释\n|bar\nabc|xyz")

        assertTrue(state is ReplaceImportState.PartialFailed)
        val partial = state as ReplaceImportState.PartialFailed
        assertEquals(1, partial.validCount)
        assertEquals(1, partial.invalidCount)
        val failure = partial.invalid.single()
        assertEquals(2, failure.lineNumber)
        assertEquals(ImportInvalidReason.EMPTY_PATTERN, failure.reason)
    }

    @Test
    fun `missing replacement fails with line number`() {
        val state = validate("foo|\nbar|baz")

        assertTrue(state is ReplaceImportState.PartialFailed)
        val partial = state as ReplaceImportState.PartialFailed
        assertEquals(1, partial.validCount)
        assertEquals(1, partial.invalidCount)
        val failure = partial.invalid.single()
        assertEquals(1, failure.lineNumber)
        assertEquals(ImportInvalidReason.EMPTY_REPLACEMENT, failure.reason)
    }

    @Test
    fun `single segment line fails as missing replacement`() {
        val state = validate("foo")

        assertTrue(state is ReplaceImportState.AllFailed)
        val allFailed = state as ReplaceImportState.AllFailed
        assertEquals(1, allFailed.invalidCount)
        assertEquals(ImportInvalidReason.EMPTY_REPLACEMENT, allFailed.invalid.single().reason)
    }

    @Test
    fun `uncompilable regex fails with line number`() {
        val state = validate("([a-z|bar")

        assertTrue(state is ReplaceImportState.AllFailed)
        val allFailed = state as ReplaceImportState.AllFailed
        val failure = allFailed.invalid.single()
        assertEquals(1, failure.lineNumber)
        assertEquals(ImportInvalidReason.REGEX_SYNTAX, failure.reason)
    }

    @Test
    fun `duplicate rules are deduped and counted`() {
        val state = validate("foo|bar\nfoo|bar")

        assertTrue(state is ReplaceImportState.ImportedComplete)
        val complete = state as ReplaceImportState.ImportedComplete
        assertEquals(1, complete.validCount)
        assertEquals(1, complete.dedupCount)
        assertEquals(1, complete.valid.single().lineNumber)
    }

    @Test
    fun `mixed partial failure carries valid and invalid with separate counts`() {
        val state = validate("foo|bar\n([a-z|bad\nabc|xyz")

        assertTrue(state is ReplaceImportState.PartialFailed)
        val partial = state as ReplaceImportState.PartialFailed
        assertEquals(2, partial.validCount)
        assertEquals(1, partial.invalidCount)
        assertEquals(0, partial.dedupCount)
        val failure = partial.invalid.single()
        assertEquals(2, failure.lineNumber)
        assertEquals(ImportInvalidReason.REGEX_SYNTAX, failure.reason)
    }

    @Test
    fun `empty text is rejected as empty file`() {
        val state = validate("")

        assertTrue(state is ReplaceImportState.Rejected)
        val rejected = state as ReplaceImportState.Rejected
        assertEquals(ImportRejectReason.EMPTY_FILE, rejected.reason)
        assertEquals(0, rejected.receivedCount)
    }

    @Test
    fun `whitespace only text is rejected as empty file`() {
        val state = validate("   \n\t\n  ")

        assertTrue(state is ReplaceImportState.Rejected)
        val rejected = state as ReplaceImportState.Rejected
        assertEquals(ImportRejectReason.EMPTY_FILE, rejected.reason)
    }

    @Test
    fun `line count over limit is rejected`() {
        val lines = List(ReplaceImportLimits.MAX_LINES + 1) { "a|b" }
        val state = validate(lines.joinToString("\n"))

        assertTrue(state is ReplaceImportState.Rejected)
        val rejected = state as ReplaceImportState.Rejected
        assertEquals(ImportRejectReason.LINES_OVER_LIMIT, rejected.reason)
        assertEquals(ReplaceImportLimits.MAX_LINES + 1, rejected.receivedCount)
        assertEquals(ReplaceImportLimits.MAX_LINES, rejected.limit)
    }

    @Test
    fun `every invalid line lands in all failed state`() {
        val state = validate("|bar\nfoo|")

        assertTrue(state is ReplaceImportState.AllFailed)
        val allFailed = state as ReplaceImportState.AllFailed
        assertEquals(2, allFailed.invalidCount)
        assertEquals(
            listOf(ImportInvalidReason.EMPTY_PATTERN, ImportInvalidReason.EMPTY_REPLACEMENT),
            allFailed.invalid.map { it.reason },
        )
        assertEquals(listOf(1, 2), allFailed.invalid.map { it.lineNumber })
    }

    @Test
    fun `valid and invalid entries are sorted by line number stably`() {
        val state = validate("|bad\na|b\n([x|bad\nc|d")

        assertTrue(state is ReplaceImportState.PartialFailed)
        val partial = state as ReplaceImportState.PartialFailed
        assertEquals(listOf(2, 4), partial.valid.map { it.lineNumber })
        assertEquals(listOf(1, 3), partial.invalid.map { it.lineNumber })
    }

    @Test
    fun `validation is idempotent for the same input`() {
        val text = "foo|bar\n([a-z|bad\nabc|xyz\nfoo|bar"
        val first = validate(text)
        val second = validate(text)

        assertEquals(first, second)
    }

    @Test
    fun `illegal flag token fails with line number`() {
        val state = validate("foo|bar|weird")

        assertTrue(state is ReplaceImportState.AllFailed)
        val allFailed = state as ReplaceImportState.AllFailed
        val failure = allFailed.invalid.single()
        assertEquals(1, failure.lineNumber)
        assertEquals(ImportInvalidReason.INVALID_FLAG, failure.reason)
    }

    @Test
    fun `large sample under limit keeps count and order`() {
        val sampleSize = 150
        val lines = List(sampleSize) { index -> "pattern${index}|replacement${index}" }
        val state = validate(lines.joinToString("\n"))

        assertTrue(state is ReplaceImportState.ImportedComplete)
        val complete = state as ReplaceImportState.ImportedComplete
        assertEquals(sampleSize, complete.validCount)
        assertEquals(sampleSize, complete.valid.last().lineNumber)
        assertEquals(
            (1..sampleSize).toList(),
            complete.valid.map { it.lineNumber },
        )
    }

    @Test
    fun `literal flag bypasses regex compilation`() {
        val state = validate("a[|x|literal")

        assertTrue(state is ReplaceImportState.ImportedComplete)
        val entry = (state as ReplaceImportState.ImportedComplete).valid.single()
        assertFalse(entry.isRegex)
        assertEquals("a[", entry.pattern)
    }

    @Test
    fun `rule count over limit is rejected`() {
        val lines = List(ReplaceImportLimits.MAX_RULES + 1) { "a|b" }
        val state = validate(lines.joinToString("\n"))

        assertTrue(state is ReplaceImportState.Rejected)
        val rejected = state as ReplaceImportState.Rejected
        assertEquals(ImportRejectReason.RULES_OVER_LIMIT, rejected.reason)
        assertEquals(ReplaceImportLimits.MAX_RULES + 1, rejected.receivedCount)
        assertEquals(ReplaceImportLimits.MAX_RULES, rejected.limit)
    }

    @Test
    fun `comment only file is rejected as empty file`() {
        val state = validate("# 仅注释\n# 另一行注释")

        assertTrue(state is ReplaceImportState.Rejected)
        assertEquals(ImportRejectReason.EMPTY_FILE, (state as ReplaceImportState.Rejected).reason)
    }

    @Test
    fun `reset event returns empty baseline rejected state`() {
        val busy = validate("foo|bar")
        val state = ReplaceImportValidator.reduce(busy, ReplaceImportEvent.Reset)

        assertTrue(state is ReplaceImportState.Rejected)
        assertEquals(ImportRejectReason.EMPTY_FILE, (state as ReplaceImportState.Rejected).reason)
    }

    @Test
    fun `explicit regex flag is accepted`() {
        val state = validate("foo|bar|regex")

        assertTrue(state is ReplaceImportState.ImportedComplete)
        val entry = (state as ReplaceImportState.ImportedComplete).valid.single()
        assertTrue(entry.isRegex)
    }

    @Test
    fun `extra segments beyond three fail as invalid flag`() {
        val state = validate("foo|bar|literal|extra")

        assertTrue(state is ReplaceImportState.AllFailed)
        val failure = (state as ReplaceImportState.AllFailed).invalid.single()
        assertEquals(ImportInvalidReason.INVALID_FLAG, failure.reason)
        assertEquals(1, failure.lineNumber)
    }
}
