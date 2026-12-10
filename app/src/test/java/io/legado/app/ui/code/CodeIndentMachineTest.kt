package io.legado.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编辑器缩进裁决器单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：软缩进 2 / 4 / 8 三档、硬 Tab 制表位对齐（列 3→4、列 5→8、正好整除跳档）、
 * Tab 宽 8、混用拒绝带冲突列、全角空格 / 不间断空格拒绝、零缩进空行、纯空格行、纯 Tab 行、
 * 宽度非法拒绝、风格不匹配拒绝、幂等重算、多层嵌套、末尾空白不计缩进、字符数与显示列数区分、
 * 状态机事件迁移与批量序稳定；断言全部落到具体分支类别 / 数值 / 原因细节，不做非空类假断言。
 */
class CodeIndentMachineTest {
    private fun fail(message: String): Nothing = throw AssertionError(message)

    private fun soft(spaces: Int): CodeIndentConfig =
        CodeIndentConfig(IndentStyle.SOFT_SPACES, spaces, 4)

    private fun hard(tabWidth: Int): CodeIndentConfig =
        CodeIndentConfig(IndentStyle.HARD_TAB, 4, tabWidth)

    private fun asLineIndent(state: CodeIndentState): CodeIndentState.LineIndent =
        when (state) {
            is CodeIndentState.LineIndent -> state
            else -> fail("期望行首缩进量，实际：$state")
        }

    private fun asRejected(state: CodeIndentState): CodeIndentState.Rejected =
        when (state) {
            is CodeIndentState.Rejected -> state
            else -> fail("期望拒绝，实际：$state")
        }

    private fun asApplied(state: CodeIndentState): CodeIndentState.Applied =
        when (state) {
            is CodeIndentState.Applied -> state
            else -> fail("期望已应用配置，实际：$state")
        }

    // ---------- 软缩进三档 ----------

    @Test
    fun `soft indent two spaces aligns to one level`() {
        val indent = asLineIndent(CodeIndentMachine.analyze("  a", soft(2)))

        assertEquals(2, indent.leadingChars)
        assertEquals(2, indent.displayColumns)
        assertEquals(1, indent.indentLevel)
        assertEquals(IndentStyle.SOFT_SPACES, indent.leadingStyle)
    }

    @Test
    fun `soft indent four spaces aligns to one level`() {
        val indent = asLineIndent(CodeIndentMachine.analyze("    a", soft(4)))

        assertEquals(4, indent.leadingChars)
        assertEquals(4, indent.displayColumns)
        assertEquals(1, indent.indentLevel)
    }

    @Test
    fun `soft indent eight spaces aligns to one level`() {
        val indent = asLineIndent(CodeIndentMachine.analyze("        a", soft(8)))

        assertEquals(8, indent.leadingChars)
        assertEquals(8, indent.displayColumns)
        assertEquals(1, indent.indentLevel)
    }

    // ---------- 硬 Tab 制表位 ----------

    @Test
    fun `hard tab width four advances first stop to column four`() {
        val indent = asLineIndent(CodeIndentMachine.analyze("\ta", hard(4)))

        assertEquals(1, indent.leadingChars)
        assertEquals(4, indent.displayColumns)
        assertEquals(1, indent.indentLevel)
        assertEquals(IndentStyle.HARD_TAB, indent.leadingStyle)
    }

    @Test
    fun `tab stop after column three goes to four`() {
        assertEquals(4, CodeIndentMachine.tabStopAfter(3, 4))
    }

    @Test
    fun `tab stop after column five goes to eight`() {
        assertEquals(8, CodeIndentMachine.tabStopAfter(5, 4))
    }

    @Test
    fun `hard tab width eight advances stop to column eight`() {
        val indent = asLineIndent(CodeIndentMachine.analyze("\ta", hard(8)))

        assertEquals(1, indent.leadingChars)
        assertEquals(8, indent.displayColumns)
        assertEquals(8, CodeIndentMachine.tabStopAfter(3, 8))
        assertEquals(8, CodeIndentMachine.tabStopAfter(7, 8))
    }

    @Test
    fun `tab stop at exact multiple advances to next stop`() {
        assertEquals(8, CodeIndentMachine.tabStopAfter(4, 4))
        assertEquals(16, CodeIndentMachine.tabStopAfter(8, 8))
    }

    // ---------- 拒绝分支 ----------

    @Test
    fun `mixed tab and space rejected with first conflict column`() {
        val leadingSpaceThenTab = asRejected(CodeIndentMachine.analyze(" \ta", soft(4)))
        assertEquals(IndentRejectReason.MIXED_TAB_AND_SPACE, leadingSpaceThenTab.reason)
        assertEquals(1, leadingSpaceThenTab.conflictColumn)

        val leadingTabThenSpace = asRejected(CodeIndentMachine.analyze("\t a", hard(4)))
        assertEquals(IndentRejectReason.MIXED_TAB_AND_SPACE, leadingTabThenSpace.reason)
        assertEquals(1, leadingTabThenSpace.conflictColumn)
        assertTrue(leadingTabThenSpace.detail.contains("混用"))
    }

    @Test
    fun `full width space rejected with column and detail`() {
        val rejected = asRejected(CodeIndentMachine.analyze("　a", soft(4)))

        assertEquals(IndentRejectReason.ILLEGAL_LEADING_CHARACTER, rejected.reason)
        assertEquals(0, rejected.conflictColumn)
        assertTrue(rejected.detail.contains("3000"))
        assertTrue(rejected.detail.contains("全角空格"))
    }

    @Test
    fun `non breaking space rejected as illegal character`() {
        val rejected = asRejected(CodeIndentMachine.analyze(" a", soft(4)))

        assertEquals(IndentRejectReason.ILLEGAL_LEADING_CHARACTER, rejected.reason)
        assertEquals(0, rejected.conflictColumn)
        assertTrue(rejected.detail.contains("00A0"))
    }

    @Test
    fun `soft indent width outside allowed set rejected`() {
        val rejected = asRejected(CodeIndentMachine.validateConfig(soft(3)))

        assertEquals(IndentRejectReason.WIDTH_NOT_ALLOWED, rejected.reason)
        assertTrue(rejected.detail.contains("3"))
        assertTrue(rejected.detail.contains("2") || rejected.detail.contains("4"))
    }

    @Test
    fun `tab width outside allowed set rejected`() {
        val rejected = asRejected(CodeIndentMachine.validateConfig(hard(6)))

        assertEquals(IndentRejectReason.WIDTH_NOT_ALLOWED, rejected.reason)
        assertTrue(rejected.detail.contains("6"))
    }

    @Test
    fun `soft config with leading tab rejected as style mismatch`() {
        val rejected = asRejected(CodeIndentMachine.analyze("\ta", soft(4)))

        assertEquals(IndentRejectReason.STYLE_MISMATCH, rejected.reason)
        assertTrue(rejected.detail.contains("Tab"))
    }

    @Test
    fun `hard config with leading space rejected as style mismatch`() {
        val rejected = asRejected(CodeIndentMachine.analyze("  a", hard(4)))

        assertEquals(IndentRejectReason.STYLE_MISMATCH, rejected.reason)
        assertTrue(rejected.detail.contains("空格"))
    }

    // ---------- 空行 / 纯空白行 ----------

    @Test
    fun `empty line has zero indent and is legal`() {
        val indent = asLineIndent(CodeIndentMachine.analyze("", soft(4)))

        assertEquals(0, indent.leadingChars)
        assertEquals(0, indent.displayColumns)
        assertEquals(0, indent.indentLevel)
    }

    @Test
    fun `pure space line is legal`() {
        val indent = asLineIndent(CodeIndentMachine.analyze("   ", soft(4)))

        assertEquals(3, indent.leadingChars)
        assertEquals(3, indent.displayColumns)
        assertEquals(0, indent.indentLevel)
    }

    @Test
    fun `pure tab line is legal`() {
        val indent = asLineIndent(CodeIndentMachine.analyze("\t\t", hard(4)))

        assertEquals(2, indent.leadingChars)
        assertEquals(8, indent.displayColumns)
        assertEquals(2, indent.indentLevel)
    }

    // ---------- 换算口径 ----------

    @Test
    fun `multi level nested indent counted per level`() {
        val softNested = asLineIndent(CodeIndentMachine.analyze("        a", soft(4)))
        assertEquals(8, softNested.leadingChars)
        assertEquals(2, softNested.indentLevel)

        val hardNested = asLineIndent(CodeIndentMachine.analyze("\t\t\t", hard(8)))
        assertEquals(3, hardNested.leadingChars)
        assertEquals(24, hardNested.displayColumns)
        assertEquals(3, hardNested.indentLevel)
    }

    @Test
    fun `trailing whitespace not counted as indent`() {
        val indent = asLineIndent(CodeIndentMachine.analyze("  a  ", soft(4)))

        assertEquals(2, indent.leadingChars)
        assertEquals(2, indent.displayColumns)
    }

    @Test
    fun `leading chars differ from display columns for hard tab`() {
        val indent = asLineIndent(CodeIndentMachine.analyze("\t", hard(4)))

        assertEquals(1, indent.leadingChars)
        assertEquals(4, indent.displayColumns)
        assertTrue(indent.leadingChars != indent.displayColumns)
    }

    // ---------- 幂等 / 批量 / 状态机 ----------

    @Test
    fun `reanalysis of same line is idempotent`() {
        val first = CodeIndentMachine.analyze("    foo", soft(4))
        val second = CodeIndentMachine.analyze("    foo", soft(4))

        assertEquals(first, second)
        assertEquals(4, asLineIndent(second).leadingChars)
    }

    @Test
    fun `analyze all preserves input order and size`() {
        val lines = listOf("a", "  b", "\tc", "    d")

        val states = CodeIndentMachine.analyzeAll(lines, soft(4))

        assertEquals(lines.size, states.size)
        assertEquals(0, asLineIndent(states[0]).leadingChars)
        assertEquals(2, asLineIndent(states[1]).leadingChars)
        assertTrue(states[2] is CodeIndentState.Rejected)
        assertEquals(4, asLineIndent(states[3]).leadingChars)
    }

    @Test
    fun `machine applies config analyzes and resets`() {
        val initial = CodeIndentMachine.initial()
        assertTrue(initial is CodeIndentState.Applied)

        val configured = CodeIndentMachine.reduce(
            initial,
            CodeIndentEvent.ApplyConfig(soft(8)),
        )
        assertEquals(8, asApplied(configured).config.softIndentSpaces)

        val analyzed = CodeIndentMachine.reduce(
            configured,
            CodeIndentEvent.AnalyzeLine("        x"),
        )
        // level = 前导空格 / softIndent = 8 / 8 = 1。
        assertEquals(1, asLineIndent(analyzed).indentLevel)

        val reset = CodeIndentMachine.reduce(analyzed, CodeIndentEvent.Reset)
        assertEquals(CodeIndentConfig.default, asApplied(reset).config)
    }

    @Test
    fun `invalid config applied event lands rejected state`() {
        val rejected = CodeIndentMachine.reduce(
            CodeIndentMachine.initial(),
            CodeIndentEvent.ApplyConfig(soft(5)),
        )

        assertEquals(IndentRejectReason.WIDTH_NOT_ALLOWED, asRejected(rejected).reason)
    }
}
