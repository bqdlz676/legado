package io.legado.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行号栏宽度与折行对齐解析器单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：位数随行数增长、短文件地板位数、四位千行、超限夹取并保留原始位数、续行偏移对齐起点、
 * 零行空态、栏宽恰等于字符宽放行、幂等、状态机 Resolve / Reset 迁移、六位内不夹取；六类拒绝
 * 支各 ≥1 测：负行数、字符宽为零 / 为负、负缩进、栏宽小于字符宽、行号越界、折行序号非法、
 * 行号与折行同时越界、续行缺首行、配置非法（上限小于地板 / 地板小于 1）。断言全部落到具体
 * 分支类别 / 位数 / 宽度单位 / 触发行号，不做非空类假断言。
 */
class GutterWidthResolverTest {
    private fun fail(message: String): Nothing = throw AssertionError(message)

    private fun row(line: Int, continuation: Boolean, wrapIndex: Int): GutterWidthRow =
        GutterWidthRow(lineNumber = line, isContinuation = continuation, wrapIndex = wrapIndex)

    private fun plainRows(totalLines: Int): List<GutterWidthRow> =
        (1..totalLines).map { row(it, false, 0) }

    private fun request(
        totalLines: Int = 3,
        charWidth: Int = 8,
        gutterColumnWidth: Int = 64,
        continuationIndent: Int = 2,
        rows: List<GutterWidthRow> = plainRows(3),
        config: GutterWidthConfig = GutterWidthConfig.default,
    ): GutterWidthRequest = GutterWidthRequest(
        totalLines = totalLines,
        charWidth = charWidth,
        gutterColumnWidth = gutterColumnWidth,
        continuationIndent = continuationIndent,
        rows = rows,
        config = config,
    )

    private fun asResolved(state: GutterWidthState): GutterWidthState.Resolved =
        when (state) {
            is GutterWidthState.Resolved -> state
            else -> fail("期望已解析，实际：$state")
        }

    private fun asEmpty(state: GutterWidthState): GutterWidthState.Empty =
        when (state) {
            is GutterWidthState.Empty -> state
            else -> fail("期望空态，实际：$state")
        }

    private fun asRejected(state: GutterWidthState): GutterWidthState.Rejected =
        when (state) {
            is GutterWidthState.Rejected -> state
            else -> fail("期望拒绝，实际：$state")
        }

    // ---------- 主路径：位数与栏宽 ----------

    @Test
    fun `three digits for hundred twenty lines and gutter width three times char width`() {
        val state = GutterWidthResolver.resolve(
            request(totalLines = 120, rows = listOf(row(120, false, 0))),
        )

        val resolved = asResolved(state)
        assertEquals(3, resolved.digits)
        assertEquals(3, resolved.rawDigits)
        assertFalse(resolved.digitsClamped)
        assertEquals(24, resolved.gutterWidthUnits)
    }

    @Test
    fun `short file keeps floor digits`() {
        val state = GutterWidthResolver.resolve(
            request(totalLines = 1, rows = listOf(row(1, false, 0))),
        )

        val resolved = asResolved(state)
        assertEquals(GutterWidthConfig.default.minDigits, resolved.digits)
        assertEquals(1, resolved.rawDigits)
        assertEquals(24, resolved.gutterWidthUnits)
    }

    @Test
    fun `four digits for thousand two hundred lines`() {
        val state = GutterWidthResolver.resolve(
            request(totalLines = 1200, rows = listOf(row(1200, false, 0))),
        )

        val resolved = asResolved(state)
        assertEquals(4, resolved.digits)
        assertEquals(4, resolved.rawDigits)
        assertEquals(32, resolved.gutterWidthUnits)
    }

    @Test
    fun `six digits within cap keeps clamp flag false`() {
        val state = GutterWidthResolver.resolve(
            request(totalLines = 999_999, rows = listOf(row(999_999, false, 0))),
        )

        val resolved = asResolved(state)
        assertEquals(6, resolved.digits)
        assertEquals(6, resolved.rawDigits)
        assertFalse(resolved.digitsClamped)
    }

    @Test
    fun `overflow digits clamped to cap and raw digits retained`() {
        val state = GutterWidthResolver.resolve(
            request(totalLines = 1_000_000, rows = listOf(row(1_000_000, false, 0))),
        )

        val resolved = asResolved(state)
        assertEquals(7, resolved.rawDigits)
        assertEquals(6, resolved.digits)
        assertTrue(resolved.digitsClamped)
        assertEquals(48, resolved.gutterWidthUnits)
    }

    @Test
    fun `continuation offset starts after gutter edge plus indent`() {
        val state = GutterWidthResolver.resolve(
            request(totalLines = 3, continuationIndent = 2, charWidth = 8),
        )

        val resolved = asResolved(state)
        assertEquals(24, resolved.gutterWidthUnits)
        assertEquals(40, resolved.continuationOffsetUnits)
    }

    @Test
    fun `column width equal to char width accepted`() {
        val state = GutterWidthResolver.resolve(
            request(
                totalLines = 1,
                charWidth = 8,
                gutterColumnWidth = 8,
                rows = listOf(row(1, false, 0)),
            ),
        )

        val resolved = asResolved(state)
        assertEquals(8, resolved.charWidth)
        assertEquals(24, resolved.gutterWidthUnits)
    }

    @Test
    fun `zero total lines yields empty state with floor gutter width`() {
        val state = GutterWidthResolver.resolve(
            request(totalLines = 0, rows = emptyList()),
        )

        val empty = asEmpty(state)
        assertEquals(0, empty.totalLines)
        assertEquals(GutterWidthConfig.default.minDigits, empty.digits)
        assertEquals(24, empty.gutterWidthUnits)
    }

    @Test
    fun `resolution is idempotent on repeated call`() {
        val req = request(totalLines = 42, continuationIndent = 3)
        assertEquals(GutterWidthResolver.resolve(req), GutterWidthResolver.resolve(req))
    }

    // ---------- 状态机迁移 ----------

    @Test
    fun `resolve event delegates to resolver and keeps layout`() {
        val state = GutterWidthMachine.reduce(
            GutterWidthMachine.initial(),
            GutterWidthEvent.Resolve(request(totalLines = 5)),
        )

        val resolved = asResolved(state)
        assertEquals(5, resolved.totalLines)
        assertEquals(3, resolved.digits)
    }

    @Test
    fun `reset event returns to initial empty state`() {
        val busy = GutterWidthMachine.reduce(
            GutterWidthMachine.initial(),
            GutterWidthEvent.Resolve(request(totalLines = 8)),
        )
        assertTrue(busy is GutterWidthState.Resolved)

        val reset = GutterWidthMachine.reduce(busy, GutterWidthEvent.Reset)
        val empty = asEmpty(reset)
        assertEquals(0, empty.totalLines)
        assertTrue(empty.gutterWidthUnits == 0)
    }

    // ---------- 拒绝边界：总行数 ----------

    @Test
    fun `negative total lines rejected`() {
        val state = GutterWidthResolver.resolve(request(totalLines = -3, rows = emptyList()))

        val rejected = asRejected(state)
        assertEquals(GutterWidthRejectReason.NEGATIVE_LINE_COUNT, rejected.reason)
        assertTrue(rejected.detail.contains("-3"))
    }

    // ---------- 拒绝边界：字符宽 ----------

    @Test
    fun `zero char width rejected`() {
        val state = GutterWidthResolver.resolve(request(charWidth = 0))

        val rejected = asRejected(state)
        assertEquals(GutterWidthRejectReason.INVALID_CHAR_WIDTH, rejected.reason)
    }

    @Test
    fun `negative char width rejected`() {
        val state = GutterWidthResolver.resolve(request(charWidth = -4))

        val rejected = asRejected(state)
        assertEquals(GutterWidthRejectReason.INVALID_CHAR_WIDTH, rejected.reason)
        assertTrue(rejected.detail.contains("-4"))
    }

    // ---------- 拒绝边界：续行缩进 ----------

    @Test
    fun `negative continuation indent rejected`() {
        val state = GutterWidthResolver.resolve(request(continuationIndent = -1))

        val rejected = asRejected(state)
        assertEquals(GutterWidthRejectReason.NEGATIVE_CONTINUATION_INDENT, rejected.reason)
        assertTrue(rejected.detail.contains("-1"))
    }

    // ---------- 拒绝边界：栏宽 ----------

    @Test
    fun `column width smaller than char width rejected`() {
        val state = GutterWidthResolver.resolve(
            request(charWidth = 10, gutterColumnWidth = 8),
        )

        val rejected = asRejected(state)
        assertEquals(GutterWidthRejectReason.COLUMN_WIDTH_SMALLER_THAN_CHAR, rejected.reason)
        assertTrue(rejected.detail.contains("8"))
        assertTrue(rejected.detail.contains("10"))
    }

    // ---------- 拒绝边界：视觉行归属与折行序号 ----------

    @Test
    fun `row line number out of bounds rejected with valid wrap index`() {
        val state = GutterWidthResolver.resolve(
            request(totalLines = 3, rows = listOf(row(5, false, 0))),
        )

        val rejected = asRejected(state)
        assertEquals(GutterWidthRejectReason.ROW_OUT_OF_BOUNDS, rejected.reason)
        assertEquals(5, rejected.offendingLine)
    }

    @Test
    fun `continuation with wrap index zero rejected`() {
        val state = GutterWidthResolver.resolve(
            request(totalLines = 1, rows = listOf(row(1, true, 0))),
        )

        val rejected = asRejected(state)
        assertEquals(GutterWidthRejectReason.ILLEGAL_WRAP_INDEX, rejected.reason)
        assertEquals(1, rejected.offendingLine)
    }

    @Test
    fun `continuation without head row rejected`() {
        val state = GutterWidthResolver.resolve(
            request(totalLines = 1, rows = listOf(row(1, true, 1))),
        )

        val rejected = asRejected(state)
        assertEquals(GutterWidthRejectReason.ILLEGAL_WRAP_INDEX, rejected.reason)
    }

    @Test
    fun `row and wrap both out of bounds rejected together`() {
        val state = GutterWidthResolver.resolve(
            request(totalLines = 3, rows = listOf(row(0, true, 0))),
        )

        val rejected = asRejected(state)
        assertEquals(GutterWidthRejectReason.ROW_AND_WRAP_OUT_OF_BOUNDS, rejected.reason)
        assertEquals(0, rejected.offendingLine)
        assertTrue(rejected.detail.contains("0"))
    }

    // ---------- 拒绝边界：配置 ----------

    @Test
    fun `invalid config rejected when max digits below floor`() {
        val badConfig = GutterWidthConfig(minDigits = 4, maxDigits = 2)
        val state = GutterWidthResolver.resolve(request(config = badConfig))

        val rejected = asRejected(state)
        assertEquals(GutterWidthRejectReason.INVALID_CONFIG, rejected.reason)
        assertTrue(rejected.detail.contains("2"))
        assertTrue(rejected.detail.contains("4"))
    }

    @Test
    fun `invalid config rejected when floor below one`() {
        val badConfig = GutterWidthConfig(minDigits = 0, maxDigits = 6)
        val state = GutterWidthResolver.resolve(request(config = badConfig))

        val rejected = asRejected(state)
        assertEquals(GutterWidthRejectReason.INVALID_CONFIG, rejected.reason)
    }
}
