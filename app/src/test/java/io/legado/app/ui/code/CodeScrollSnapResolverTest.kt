package io.legado.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 代码块横向滚动吸附字符列位解析器单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：偏移吸附到最近整列、half-up 中点进档、缩放因子变化后列宽重算、超内容宽夹取并保留
 * 原始偏移、越过末列夹取并保留原始列位、容差判定、幂等、状态机 Resolve / Reset 迁移；
 * 六类拒绝支各 ≥1 测：列宽为零 / 为负、缩放因子为零 / 为负、偏移为负、内容宽为零 / 为负、
 * 容差越界（负 / 超百）、缩放后派生有效列宽非正。断言全部落到具体列位 / 偏移 / 宽度单位 /
 * 拒绝类别与触发取值，不做非空类假断言。
 */
class CodeScrollSnapResolverTest {
    private fun fail(message: String): Nothing = throw AssertionError(message)

    private fun request(
        baseColumnWidth: Int = 10,
        zoomPercent: Int = 100,
        scrollOffset: Int = 0,
        contentWidth: Int = 100,
        config: CodeScrollSnapConfig = CodeScrollSnapConfig.default,
    ): CodeScrollSnapRequest = CodeScrollSnapRequest(
        baseColumnWidth = baseColumnWidth,
        zoomPercent = zoomPercent,
        scrollOffset = scrollOffset,
        contentWidth = contentWidth,
        config = config,
    )

    private fun asResolved(state: CodeScrollSnapState): CodeScrollSnapState.Resolved =
        when (state) {
            is CodeScrollSnapState.Resolved -> state
            else -> fail("期望已解析，实际：$state")
        }

    private fun asRejected(state: CodeScrollSnapState): CodeScrollSnapState.Rejected =
        when (state) {
            is CodeScrollSnapState.Rejected -> state
            else -> fail("期望拒绝，实际：$state")
        }

    // ---------- 主路径：整列吸附 ----------

    @Test
    fun `zero offset snaps to first column and inside tolerance`() {
        val resolved = asResolved(CodeScrollSnapResolver.resolve(request(scrollOffset = 0)))

        assertEquals(0, resolved.rawIndex)
        assertEquals(0, resolved.columnIndex)
        assertEquals(0, resolved.snappedOffset)
        assertEquals(0, resolved.distanceToBoundary)
        assertTrue(resolved.withinTolerance)
        assertFalse(resolved.offsetClamped)
        assertFalse(resolved.beyondLastColumn)
    }

    @Test
    fun `offset one unit from boundary stays within tolerance`() {
        val resolved = asResolved(CodeScrollSnapResolver.resolve(request(scrollOffset = 1)))

        assertEquals(0, resolved.columnIndex)
        assertEquals(0, resolved.snappedOffset)
        assertEquals(1, resolved.distanceToBoundary)
        assertTrue(resolved.withinTolerance)
    }

    @Test
    fun `below midpoint stays on current column`() {
        val resolved = asResolved(CodeScrollSnapResolver.resolve(request(scrollOffset = 4)))

        assertEquals(0, resolved.rawIndex)
        assertEquals(0, resolved.columnIndex)
        assertEquals(0, resolved.snappedOffset)
        assertEquals(4, resolved.distanceToBoundary)
        assertFalse(resolved.withinTolerance)
    }

    @Test
    fun `half column rounds up to next column by half up order`() {
        val resolved = asResolved(CodeScrollSnapResolver.resolve(request(scrollOffset = 15)))

        assertEquals(2, resolved.rawIndex)
        assertEquals(2, resolved.columnIndex)
        assertEquals(20, resolved.snappedOffset)
        assertEquals(5, resolved.distanceToBoundary)
        assertFalse(resolved.withinTolerance)
    }

    @Test
    fun `offset nearer later column snaps there`() {
        val resolved = asResolved(CodeScrollSnapResolver.resolve(request(scrollOffset = 25)))

        assertEquals(3, resolved.rawIndex)
        assertEquals(3, resolved.columnIndex)
        assertEquals(30, resolved.snappedOffset)
        assertEquals(5, resolved.distanceToBoundary)
        assertFalse(resolved.withinTolerance)
    }

    // ---------- 缩放：列宽重算 ----------

    @Test
    fun `zoom factor two hundred recomputes wider effective column width`() {
        val resolved = asResolved(
            CodeScrollSnapResolver.resolve(
                request(zoomPercent = 200, scrollOffset = 25),
            ),
        )

        assertEquals(20, resolved.effColumnWidth)
        assertEquals(5, resolved.lastColumn)
        assertEquals(1, resolved.columnIndex)
        assertEquals(20, resolved.snappedOffset)
        assertEquals(5, resolved.distanceToBoundary)
        assertTrue(resolved.withinTolerance)
    }

    @Test
    fun `zoom factor fifty recomputes narrower effective column width`() {
        val resolved = asResolved(
            CodeScrollSnapResolver.resolve(
                request(zoomPercent = 50, scrollOffset = 12),
            ),
        )

        assertEquals(5, resolved.effColumnWidth)
        assertEquals(20, resolved.lastColumn)
        assertEquals(2, resolved.columnIndex)
        assertEquals(10, resolved.snappedOffset)
        assertEquals(2, resolved.distanceToBoundary)
        assertFalse(resolved.withinTolerance)
    }

    // ---------- 夹取：超内容宽 ----------

    @Test
    fun `offset beyond content width clamped to edge and raw offset retained`() {
        val resolved = asResolved(
            CodeScrollSnapResolver.resolve(request(scrollOffset = 150, contentWidth = 100)),
        )

        assertTrue(resolved.offsetClamped)
        assertEquals(150, resolved.rawOffset)
        assertEquals(100, resolved.contentWidth)
        assertEquals(10, resolved.columnIndex)
        assertEquals(100, resolved.snappedOffset)
        assertEquals(0, resolved.distanceToBoundary)
        assertTrue(resolved.withinTolerance)
    }

    @Test
    fun `offset equal to content width not flagged clamped`() {
        val resolved = asResolved(
            CodeScrollSnapResolver.resolve(request(scrollOffset = 100, contentWidth = 100)),
        )

        assertFalse(resolved.offsetClamped)
        assertEquals(100, resolved.rawOffset)
        assertEquals(10, resolved.columnIndex)
        assertEquals(100, resolved.snappedOffset)
    }

    // ---------- 夹取：越过末列 ----------

    @Test
    fun `adsorption beyond last column clamps to last column and keeps raw index`() {
        val resolved = asResolved(
            CodeScrollSnapResolver.resolve(request(scrollOffset = 95, contentWidth = 95)),
        )

        assertTrue(resolved.beyondLastColumn)
        assertEquals(10, resolved.rawIndex)
        assertEquals(9, resolved.lastColumn)
        assertEquals(9, resolved.columnIndex)
        assertEquals(90, resolved.snappedOffset)
        assertEquals(95, resolved.rawOffset)
        assertEquals(5, resolved.distanceToBoundary)
    }

    @Test
    fun `resolution is idempotent on repeated call`() {
        val req = request(scrollOffset = 37, contentWidth = 84)
        assertEquals(CodeScrollSnapResolver.resolve(req), CodeScrollSnapResolver.resolve(req))
    }

    // ---------- 状态机迁移 ----------

    @Test
    fun `resolve event delegates to resolver and keeps snapped layout`() {
        val state = CodeScrollSnapMachine.reduce(
            CodeScrollSnapMachine.initial(),
            CodeScrollSnapEvent.Resolve(request(scrollOffset = 25)),
        )

        val resolved = asResolved(state)
        assertEquals(3, resolved.columnIndex)
        assertEquals(30, resolved.snappedOffset)
    }

    @Test
    fun `reset event returns to initial empty state`() {
        val busy = CodeScrollSnapMachine.reduce(
            CodeScrollSnapMachine.initial(),
            CodeScrollSnapEvent.Resolve(request(scrollOffset = 25)),
        )
        assertTrue(busy is CodeScrollSnapState.Resolved)

        val reset = CodeScrollSnapMachine.reduce(busy, CodeScrollSnapEvent.Reset)
        assertEquals(CodeScrollSnapMachine.initial(), reset)
        assertEquals(0, asResolved(reset).snappedOffset)
        assertFalse(asResolved(reset).withinTolerance)
    }

    // ---------- 拒绝边界：基准列宽 ----------

    @Test
    fun `zero base column width rejected`() {
        val rejected = asRejected(
            CodeScrollSnapResolver.resolve(request(baseColumnWidth = 0)),
        )

        assertEquals(CodeScrollSnapRejectReason.INVALID_COLUMN_WIDTH, rejected.reason)
        assertEquals(0, rejected.offendingValue)
    }

    @Test
    fun `negative base column width rejected`() {
        val rejected = asRejected(
            CodeScrollSnapResolver.resolve(request(baseColumnWidth = -4)),
        )

        assertEquals(CodeScrollSnapRejectReason.INVALID_COLUMN_WIDTH, rejected.reason)
        assertEquals(-4, rejected.offendingValue)
        assertTrue(rejected.detail.contains("-4"))
    }

    // ---------- 拒绝边界：缩放因子 ----------

    @Test
    fun `zero zoom percent rejected`() {
        val rejected = asRejected(
            CodeScrollSnapResolver.resolve(request(zoomPercent = 0)),
        )

        assertEquals(CodeScrollSnapRejectReason.INVALID_ZOOM_PERCENT, rejected.reason)
        assertEquals(0, rejected.offendingValue)
    }

    @Test
    fun `negative zoom percent rejected`() {
        val rejected = asRejected(
            CodeScrollSnapResolver.resolve(request(zoomPercent = -5)),
        )

        assertEquals(CodeScrollSnapRejectReason.INVALID_ZOOM_PERCENT, rejected.reason)
        assertEquals(-5, rejected.offendingValue)
        assertTrue(rejected.detail.contains("-5"))
    }

    // ---------- 拒绝边界：偏移与内容宽 ----------

    @Test
    fun `negative scroll offset rejected`() {
        val rejected = asRejected(
            CodeScrollSnapResolver.resolve(request(scrollOffset = -1)),
        )

        assertEquals(CodeScrollSnapRejectReason.NEGATIVE_OFFSET, rejected.reason)
        assertEquals(-1, rejected.offendingValue)
        assertTrue(rejected.detail.contains("-1"))
    }

    @Test
    fun `zero content width rejected`() {
        val rejected = asRejected(
            CodeScrollSnapResolver.resolve(request(contentWidth = 0)),
        )

        assertEquals(CodeScrollSnapRejectReason.EMPTY_CONTENT_WIDTH, rejected.reason)
        assertEquals(0, rejected.offendingValue)
    }

    @Test
    fun `negative content width rejected`() {
        val rejected = asRejected(
            CodeScrollSnapResolver.resolve(request(contentWidth = -8)),
        )

        assertEquals(CodeScrollSnapRejectReason.EMPTY_CONTENT_WIDTH, rejected.reason)
        assertEquals(-8, rejected.offendingValue)
        assertTrue(rejected.detail.contains("-8"))
    }

    // ---------- 拒绝边界：容差与派生列宽 ----------

    @Test
    fun `negative tolerance percent rejected`() {
        val badConfig = CodeScrollSnapConfig(tolerancePercent = -1)
        val rejected = asRejected(
            CodeScrollSnapResolver.resolve(request(config = badConfig)),
        )

        assertEquals(CodeScrollSnapRejectReason.INVALID_TOLERANCE_PERCENT, rejected.reason)
        assertEquals(-1, rejected.offendingValue)
    }

    @Test
    fun `tolerance percent above hundred rejected`() {
        val badConfig = CodeScrollSnapConfig(tolerancePercent = 101)
        val rejected = asRejected(
            CodeScrollSnapResolver.resolve(request(config = badConfig)),
        )

        assertEquals(CodeScrollSnapRejectReason.INVALID_TOLERANCE_PERCENT, rejected.reason)
        assertEquals(101, rejected.offendingValue)
    }

    @Test
    fun `effective width non positive rejected after tiny base times tiny zoom`() {
        val rejected = asRejected(
            CodeScrollSnapResolver.resolve(request(baseColumnWidth = 1, zoomPercent = 1)),
        )

        assertEquals(CodeScrollSnapRejectReason.EFFECTIVE_WIDTH_NON_POSITIVE, rejected.reason)
        assertEquals(0, rejected.offendingValue)
    }
}
