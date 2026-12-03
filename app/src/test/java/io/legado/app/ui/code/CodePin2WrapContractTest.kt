package io.legado.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 折行决策表回归 pin2（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：阈值常量沿用既有实现，不新增口径；与既有
 * [CodeWrapperTest] 的分工：既有件推演贪心软折 / 续行缩进 / 制表展开 / 多数拒绝分支，本件只钉
 * 既有件未钉的默认配置现值、其余非法配置维度、位宽一位边界、显示宽度口径、机器初始空态与
 * 拒绝委托、次行拒绝行号、缩进恰达上限放行、复位空源，逐条回源 CodeWrapper.kt / CodeWrapState.kt 行号。
 */
class CodePin2WrapContractTest {
    private fun fail(message: String): Nothing = throw AssertionError(message)

    private val cfg = WrapConfig(maxColumns = 10, tabStops = 4, indentColumns = 4, maxGutterDigits = 6)

    private fun wrapped(result: CodeWrapState): CodeWrapState.Wrapped = when (result) {
        is CodeWrapState.Wrapped -> result
        else -> fail("期望已折行结果，实际：$result")
    }

    // ---------- 默认配置常量现状（沿用既有实现，不新增口径） ----------

    @Test
    fun `default wrap config pins eighty columns four stops four indent six gutter digits`() {
        // 被 pin：CodeWrapState.kt:42-47 default 装配 maxColumns=80 / tabStops=4 / indentColumns=4 / maxGutterDigits=6
        assertEquals(80, WrapConfig.default.maxColumns)
        assertEquals(4, WrapConfig.default.tabStops)
        assertEquals(4, WrapConfig.default.indentColumns)
        assertEquals(6, WrapConfig.default.maxGutterDigits)
    }

    // ---------- 配置闸：既有件仅钉列宽非正，本件钉其余三个维度 ----------

    @Test
    fun `non positive tab stops rejected as invalid config`() {
        // 被 pin：CodeWrapper.kt:26-33 / 191-195 tabStops > 0 为正整数闸，非法落 INVALID_CONFIG
        val bad = WrapConfig(maxColumns = 10, tabStops = 0, indentColumns = 4, maxGutterDigits = 6)
        val result = CodeWrapper.wrap("abc", bad)

        when (result) {
            is CodeWrapState.Failed -> assertEquals(WrapFailureReason.INVALID_CONFIG, result.reason)
            else -> fail("期望非法配置失败，实际：$result")
        }
    }

    @Test
    fun `non positive indent columns rejected as invalid config`() {
        // 被 pin：CodeWrapper.kt:191-195 indentColumns > 0 为正整数闸
        val bad = WrapConfig(maxColumns = 10, tabStops = 4, indentColumns = 0, maxGutterDigits = 6)
        val result = CodeWrapper.wrap("abc", bad)

        when (result) {
            is CodeWrapState.Failed -> assertEquals(WrapFailureReason.INVALID_CONFIG, result.reason)
            else -> fail("期望非法配置失败，实际：$result")
        }
    }

    @Test
    fun `non positive gutter digit limit rejected as invalid config`() {
        // 被 pin：CodeWrapper.kt:191-195 maxGutterDigits > 0 为正整数闸
        val bad = WrapConfig(maxColumns = 10, tabStops = 4, indentColumns = 4, maxGutterDigits = 0)
        val result = CodeWrapper.wrap("abc", bad)

        when (result) {
            is CodeWrapState.Failed -> assertEquals(WrapFailureReason.INVALID_CONFIG, result.reason)
            else -> fail("期望非法配置失败，实际：$result")
        }
    }

    // ---------- 位宽边界：一行一位数恰达上限放行 ----------

    @Test
    fun `single visual line fits one digit gutter without overflow`() {
        // 被 pin：CodeWrapper.kt:57-63 gutterDigits > config.maxGutterDigits 才落 GUTTER_OVERFLOW；一位数不溢出
        val oneDigit = WrapConfig(maxColumns = 10, tabStops = 4, indentColumns = 4, maxGutterDigits = 1)
        val state = wrapped(CodeWrapper.wrap("x", oneDigit))

        assertEquals(1, state.visualLineCount)
        assertEquals(1, state.gutterDigits)
    }

    // ---------- 显示宽度口径 ----------

    @Test
    fun `display width counts empty zero narrow one and hangul two`() {
        // 被 pin：CodeWrapper.kt:79 displayWidth 逐字符求和；CodeWrapper.kt:223-238 半角记 1、谚文记 2
        assertEquals(0, CodeWrapper.displayWidth(""))
        assertEquals(1, CodeWrapper.displayWidth("!"))
        assertEquals(2, CodeWrapper.displayWidth("가"))
    }

    // ---------- 状态机：初始空态与拒绝委托 ----------

    @Test
    fun `machine initial state is not wrapped with empty source`() {
        // 被 pin：CodeWrapState.kt:173-174 initial() 为未折行空态，source 为空串
        val initial = CodeWrapMachine.initial()

        when (initial) {
            is CodeWrapState.NotWrapped -> assertEquals("", initial.source)
            else -> fail("期望未折行空态，实际：$initial")
        }
    }

    @Test
    fun `wrap event delegates invalid config failure`() {
        // 被 pin：CodeWrapState.kt:185 Wrap 事件委托 CodeWrapper.wrap，失败分支原样上抛
        val bad = WrapConfig(maxColumns = 10, tabStops = 0, indentColumns = 4, maxGutterDigits = 6)
        val state = CodeWrapMachine.reduce(CodeWrapMachine.initial(), WrapEvent.Wrap("abc", bad))

        when (state) {
            is CodeWrapState.Failed -> assertEquals(WrapFailureReason.INVALID_CONFIG, state.reason)
            else -> fail("期望非法配置失败，实际：$state")
        }
    }

    // ---------- 次行拒绝：行号按原文 1 起算 ----------

    @Test
    fun `reject on second original line reports line index two`() {
        // 被 pin：CodeWrapper.kt:42-45 逐行折行 lineIndex = index + 1；CodeWrapper.kt:166-177 无断点超宽拒绝带行号 / 宽度 / 上限
        val result = CodeWrapper.wrap("x\nabcdefghijk", cfg)

        when (result) {
            is CodeWrapState.RejectedTooWide -> {
                assertEquals(2, result.lineIndex)
                assertEquals(11, result.width)
                assertEquals(10, result.limit)
            }
            else -> fail("期望超宽拒绝，实际：$result")
        }
    }

    // ---------- 缩进边界：前导缩进恰达列上限放行 ----------

    @Test
    fun `leading indent equal to column limit is accepted`() {
        // 被 pin：CodeWrapper.kt:113 判定为 leadingIndent > config.maxColumns（严格大于，等于上限不拒绝）
        val source = " ".repeat(10) + "x"
        val state = wrapped(CodeWrapper.wrap(source, cfg))

        assertEquals(2, state.visualLineCount)
        assertEquals(10, state.lines[0].leadingIndent)
        assertEquals(10, state.lines[1].leadingIndent)
        assertFalse(state.lines[0].isContinuation)
        assertTrue(state.lines[1].isContinuation)
    }

    // ---------- 复位：回到未折行空态，source 为空串 ----------

    @Test
    fun `reset event returns not wrapped with empty source`() {
        // 被 pin：CodeWrapState.kt:184 Reset 恒回到 NotWrapped("", 复位原因)
        val busy = CodeWrapMachine.reduce(CodeWrapMachine.initial(), WrapEvent.Wrap("hello", cfg))
        assertTrue(busy is CodeWrapState.Wrapped)

        val reset = CodeWrapMachine.reduce(busy, WrapEvent.Reset)
        when (reset) {
            is CodeWrapState.NotWrapped -> assertEquals("", reset.source)
            else -> fail("复位后期望未折行，实际：$reset")
        }
    }
}
