package io.legado.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 代码块折行与行号状态机单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：短行不折、恰好等于上限、上限 +1 折出续行、续行缩进保留、制表符展开与档位边界、
 * 行号位宽随行数变化、无断点超宽拒绝、空行保留、纯空白行、尾部空白裁除、全角双宽折算、
 * 总行数统计、空输入未折行、状态机复位与委托、位宽溢出失败、非法配置失败、CR 行尾裁除；
 * 断言全部落到具体行文本、列数或分支原因，不做非空类假断言。
 */
class CodeWrapperTest {
    private fun fail(message: String): Nothing = throw AssertionError(message)

    /** 小列宽配置，便于在单测里构造折行 / 续行场景。 */
    private val cfg = WrapConfig(maxColumns = 10, tabStops = 4, indentColumns = 4, maxGutterDigits = 6)

    /** 取已折行结果；非 [CodeWrapState.Wrapped] 分支直接失败。 */
    private fun wrapped(result: CodeWrapState): CodeWrapState.Wrapped = when (result) {
        is CodeWrapState.Wrapped -> result
        else -> fail("期望已折行结果，实际：$result")
    }

    // ---------- 短行与上限边界 ----------

    @Test
    fun `short line stays single wrapped line`() {
        val result = CodeWrapper.wrap("hello", cfg)

        val state = wrapped(result)
        assertEquals(1, state.visualLineCount)
        assertEquals(1, state.lines.size)
        assertFalse(state.lines[0].isContinuation)
        assertEquals("hello", state.lines[0].text)
        assertEquals(1, state.gutterDigits)
    }

    @Test
    fun `line exactly at column limit fits one line`() {
        val result = CodeWrapper.wrap("abcdefghij", cfg)

        val state = wrapped(result)
        assertEquals(1, state.visualLineCount)
        assertEquals("abcdefghij", state.lines[0].text)
    }

    @Test
    fun `one column over limit splits into continuation line`() {
        val result = CodeWrapper.wrap("abcdefghij k", cfg)

        val state = wrapped(result)
        assertEquals(2, state.visualLineCount)
        assertEquals("abcdefghij", state.lines[0].text)
        assertTrue(state.lines[1].isContinuation)
        assertEquals("k", state.lines[1].text)
    }

    @Test
    fun `total line count equals wrapped line list size`() {
        val result = CodeWrapper.wrap("alpha\nbeta\ngamma", cfg)

        val state = wrapped(result)
        assertEquals(3, state.lines.size)
        assertEquals(state.lines.size, state.visualLineCount)
    }

    // ---------- 缩进与续行 ----------

    @Test
    fun `continuation line keeps original leading indent`() {
        val result = CodeWrapper.wrap("  hello world foo", cfg)

        val state = wrapped(result)
        assertEquals(3, state.visualLineCount)
        assertEquals(2, state.lines[0].leadingIndent)
        assertTrue(state.lines[1].isContinuation)
        assertEquals("  world", state.lines[1].text)
        assertEquals(2, state.lines[1].leadingIndent)
        assertTrue(state.lines[2].text.startsWith("  "))
    }

    @Test
    fun `leading indent over column limit is rejected`() {
        val deepIndent = " ".repeat(11) + "x"
        val result = CodeWrapper.wrap(deepIndent, cfg)

        when (result) {
            is CodeWrapState.RejectedTooWide -> {
                assertEquals(1, result.lineIndex)
                assertEquals(11, result.width)
                assertEquals(10, result.limit)
                assertTrue(result.reason.isNotEmpty())
            }
            else -> fail("期望超宽拒绝，实际：$result")
        }
    }

    // ---------- 制表符展开 ----------

    @Test
    fun `tab expands to spaces up to tab stop`() {
        val result = CodeWrapper.wrap("a\tb", cfg)

        val state = wrapped(result)
        assertEquals("a   b", state.lines[0].text)
        assertEquals(5, CodeWrapper.displayWidth(state.lines[0].text))
    }

    @Test
    fun `tab advances to next stop boundary at mid column`() {
        val result = CodeWrapper.wrap("ab\tc", cfg)

        val state = wrapped(result)
        assertEquals("ab  c", state.lines[0].text)
    }

    // ---------- 行号位宽 ----------

    @Test
    fun `gutter digits grow from one to two with ten lines`() {
        val oneLine = CodeWrapper.wrap("x", cfg)
        assertEquals(1, wrapped(oneLine).gutterDigits)

        val tenLines = CodeWrapper.wrap("x\n".repeat(10).trimEnd(), cfg)
        val state = wrapped(tenLines)
        assertEquals(10, state.visualLineCount)
        assertEquals(2, state.gutterDigits)
    }

    @Test
    fun `gutter overflow fails with explicit reason`() {
        val smallGutter = WrapConfig(maxColumns = 10, tabStops = 4, indentColumns = 4, maxGutterDigits = 1)
        val result = CodeWrapper.wrap("x\n".repeat(10).trimEnd(), smallGutter)

        when (result) {
            is CodeWrapState.Failed -> {
                assertEquals(WrapFailureReason.GUTTER_OVERFLOW, result.reason)
                assertTrue(result.detail.contains("10"))
            }
            else -> fail("期望位宽溢出失败，实际：$result")
        }
    }

    // ---------- 超宽拒绝 ----------

    @Test
    fun `unbreakable oversized token is rejected with line index`() {
        val result = CodeWrapper.wrap("abcdefghijk", cfg)

        when (result) {
            is CodeWrapState.RejectedTooWide -> {
                assertEquals(1, result.lineIndex)
                assertEquals(11, result.width)
                assertEquals(10, result.limit)
                assertTrue(result.reason.contains("无断点"))
            }
            else -> fail("期望超宽拒绝，实际：$result")
        }
    }

    // ---------- 空行 / 空白行 / 尾白 ----------

    @Test
    fun `empty lines are preserved in sequence`() {
        val result = CodeWrapper.wrap("a\n\nb", cfg)

        val state = wrapped(result)
        assertEquals(3, state.visualLineCount)
        assertEquals("a", state.lines[0].text)
        assertEquals("", state.lines[1].text)
        assertEquals(0, state.lines[1].leadingIndent)
        assertEquals("b", state.lines[2].text)
    }

    @Test
    fun `pure whitespace line preserves its spaces`() {
        val result = CodeWrapper.wrap("   ", cfg)

        val state = wrapped(result)
        assertEquals(1, state.visualLineCount)
        assertEquals("   ", state.lines[0].text)
        assertEquals(3, state.lines[0].leadingIndent)
        assertFalse(state.lines[0].isContinuation)
    }

    @Test
    fun `trailing whitespace is trimmed from each line`() {
        val result = CodeWrapper.wrap("abc   \n", cfg)

        val state = wrapped(result)
        assertEquals(1, state.visualLineCount)
        assertEquals("abc", state.lines[0].text)
        assertFalse(state.lines[0].text.endsWith(" "))
    }

    @Test
    fun `carriage return line ending is stripped`() {
        val result = CodeWrapper.wrap("abc\r\n", cfg)

        val state = wrapped(result)
        assertEquals("abc", state.lines[0].text)
        assertFalse(state.lines[0].text.contains("\r"))
    }

    // ---------- 全角双宽折算 ----------

    @Test
    fun `full width characters count as double columns`() {
        assertEquals(4, CodeWrapper.displayWidth("中文"))
        assertEquals(3, CodeWrapper.displayWidth("中a"))
        assertEquals(1, CodeWrapper.displayWidth("a"))

        val result = CodeWrapper.wrap("中文", cfg.copy(maxColumns = 4))
        val state = wrapped(result)
        assertEquals(1, state.visualLineCount)
        assertEquals("中文", state.lines[0].text)
    }

    @Test
    fun `full width run beyond limit without break point is rejected`() {
        val result = CodeWrapper.wrap("中文字", cfg.copy(maxColumns = 4))

        when (result) {
            is CodeWrapState.RejectedTooWide -> {
                assertEquals(6, result.width)
                assertEquals(4, result.limit)
            }
            else -> fail("期望超宽拒绝，实际：$result")
        }
    }

    // ---------- 空输入与配置边界 ----------

    @Test
    fun `empty source returns not wrapped`() {
        val result = CodeWrapper.wrap("", cfg)

        when (result) {
            is CodeWrapState.NotWrapped -> assertTrue(result.reason.isNotEmpty())
            else -> fail("期望未折行，实际：$result")
        }
    }

    @Test
    fun `invalid config fails with explicit reason`() {
        val badConfig = WrapConfig(maxColumns = 0, tabStops = 4, indentColumns = 4, maxGutterDigits = 6)
        val result = CodeWrapper.wrap("abc", badConfig)

        when (result) {
            is CodeWrapState.Failed -> assertEquals(WrapFailureReason.INVALID_CONFIG, result.reason)
            else -> fail("期望非法配置失败，实际：$result")
        }
    }

    // ---------- 状态机事件 ----------

    @Test
    fun `reset event returns to not wrapped state`() {
        val busy = CodeWrapMachine.reduce(CodeWrapMachine.initial(), WrapEvent.Wrap("hello", cfg))
        assertTrue(busy is CodeWrapState.Wrapped)

        val reset = CodeWrapMachine.reduce(busy, WrapEvent.Reset)
        when (reset) {
            is CodeWrapState.NotWrapped -> assertTrue(reset.reason.isNotEmpty())
            else -> fail("复位后期望未折行，实际：$reset")
        }
    }

    @Test
    fun `wrap event delegates to wrapper and keeps result`() {
        val result = CodeWrapMachine.reduce(CodeWrapMachine.initial(), WrapEvent.Wrap("hi", cfg))

        val state = wrapped(result)
        assertEquals(1, state.visualLineCount)
        assertEquals("hi", state.lines[0].text)
    }

    @Test
    fun `multiple original lines are wrapped independently`() {
        val result = CodeWrapper.wrap("abcdefghij k\nmnopqrstuv w", cfg)

        val state = wrapped(result)
        assertEquals(4, state.visualLineCount)
        assertEquals("abcdefghij", state.lines[0].text)
        assertEquals("k", state.lines[1].text)
        assertEquals("mnopqrstuv", state.lines[2].text)
        assertEquals("w", state.lines[3].text)
    }
}
