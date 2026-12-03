package io.legado.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行号栏规划器单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：单行无标记仅行号、多标记同类型聚合、跨类型优先序（错误 > 断点 > 命中）、断点压命中、
 * 折行续行不重复行号、位宽三位数 / 四位数、总行数 0 空态、总行数负拒绝、折行序号非法拒绝、
 * 续行缺首行拒绝、视觉行越界拒绝、标记行号越界拒绝（下界 / 上界）、标记超上限拒绝、
 * 升序稳定、幂等、单标记、空标记集、大文件抽样、乱序输入确定序、同类型重复折叠、配置非法、
 * 状态机事件迁移；断言全部落到具体分支类别 / 位宽 / 行号 / 标记类型，不做非空类假断言。
 */
class CodeGutterPlannerTest {
    private fun fail(message: String): Nothing = throw AssertionError(message)

    private fun row(line: Int, continuation: Boolean, wrapIndex: Int): GutterRow =
        GutterRow(logicalLine = line, isContinuation = continuation, wrapIndex = wrapIndex)

    private fun marker(line: Int, type: GutterMarkerType): GutterMarker =
        GutterMarker(lineNumber = line, type = type)

    private fun plainRows(totalLines: Int): List<GutterRow> =
        (1..totalLines).map { row(it, false, 0) }

    private fun asLaidOut(state: CodeGutterState): CodeGutterState.LaidOut =
        when (state) {
            is CodeGutterState.LaidOut -> state
            else -> fail("期望已布局，实际：$state")
        }

    private fun asNoMarkers(state: CodeGutterState): CodeGutterState.NoMarkers =
        when (state) {
            is CodeGutterState.NoMarkers -> state
            else -> fail("期望无标记态，实际：$state")
        }

    private fun asRejected(state: CodeGutterState): CodeGutterState.Rejected =
        when (state) {
            is CodeGutterState.Rejected -> state
            else -> fail("期望拒绝，实际：$state")
        }

    // ---------- 主路径：仅行号 ----------

    @Test
    fun `single line without markers shows line number only`() {
        val state = CodeGutterPlanner.plan(
            totalLines = 1,
            rows = plainRows(1),
            markers = emptyList(),
        )

        val noMarkers = asNoMarkers(state)
        assertEquals(1, noMarkers.rows.size)
        assertEquals(1, noMarkers.rows[0].displayLineNumber)
        assertTrue(noMarkers.rows[0].displayLineNumber != null)
    }

    @Test
    fun `empty marker set yields no markers state`() {
        val state = CodeGutterPlanner.plan(
            totalLines = 3,
            rows = plainRows(3),
            markers = emptyList(),
        )

        val noMarkers = asNoMarkers(state)
        assertEquals(3, noMarkers.rows.size)
        assertEquals(GutterConfig.default.minGutterDigits, noMarkers.gutterDigits)
    }

    @Test
    fun `single marker lays out one aggregated entry`() {
        val state = CodeGutterPlanner.plan(
            totalLines = 2,
            rows = plainRows(2),
            markers = listOf(marker(2, GutterMarkerType.BREAKPOINT)),
        )

        val laidOut = asLaidOut(state)
        assertEquals(1, laidOut.markers.size)
        assertEquals(GutterMarkerType.BREAKPOINT, laidOut.markers[2]?.type)
    }

    // ---------- 标记聚合与优先序 ----------

    @Test
    fun `multiple markers same type aggregate per line`() {
        val state = CodeGutterPlanner.plan(
            totalLines = 5,
            rows = plainRows(5),
            markers = listOf(
                marker(2, GutterMarkerType.BREAKPOINT),
                marker(5, GutterMarkerType.BREAKPOINT),
            ),
        )

        val laidOut = asLaidOut(state)
        assertEquals(2, laidOut.markers.size)
        assertEquals(GutterMarkerType.BREAKPOINT, laidOut.markers[2]?.type)
        assertEquals(GutterMarkerType.BREAKPOINT, laidOut.markers[5]?.type)
    }

    @Test
    fun `error wins over breakpoint and hit on same line`() {
        val state = CodeGutterPlanner.plan(
            totalLines = 3,
            rows = plainRows(3),
            markers = listOf(
                marker(3, GutterMarkerType.HIT),
                marker(3, GutterMarkerType.BREAKPOINT),
                marker(3, GutterMarkerType.ERROR),
            ),
        )

        val laidOut = asLaidOut(state)
        assertEquals(1, laidOut.markers.size)
        assertEquals(GutterMarkerType.ERROR, laidOut.markers[3]?.type)
    }

    @Test
    fun `breakpoint wins over hit on same line`() {
        val state = CodeGutterPlanner.plan(
            totalLines = 4,
            rows = plainRows(4),
            markers = listOf(
                marker(4, GutterMarkerType.HIT),
                marker(4, GutterMarkerType.BREAKPOINT),
            ),
        )

        val laidOut = asLaidOut(state)
        assertEquals(GutterMarkerType.BREAKPOINT, laidOut.markers[4]?.type)
    }

    @Test
    fun `duplicate same type marker collapses to one entry`() {
        val state = CodeGutterPlanner.plan(
            totalLines = 2,
            rows = plainRows(2),
            markers = listOf(
                marker(1, GutterMarkerType.BREAKPOINT),
                marker(1, GutterMarkerType.BREAKPOINT),
            ),
        )

        val laidOut = asLaidOut(state)
        assertEquals(1, laidOut.markers.size)
        assertEquals(GutterMarkerType.BREAKPOINT, laidOut.markers[1]?.type)
    }

    // ---------- 折行归属 ----------

    @Test
    fun `wrapped continuation row does not repeat line number`() {
        val rows = listOf(
            row(1, false, 0),
            row(1, true, 1),
        )
        val state = CodeGutterPlanner.plan(totalLines = 1, rows = rows, markers = emptyList())

        val noMarkers = asNoMarkers(state)
        assertEquals(2, noMarkers.rows.size)
        assertEquals(1, noMarkers.rows[0].displayLineNumber)
        assertNull(noMarkers.rows[1].displayLineNumber)
        assertTrue(noMarkers.rows[1].isContinuation)
    }

    // ---------- 位宽 ----------

    @Test
    fun `gutter digits three for hundred lines`() {
        val state = CodeGutterPlanner.plan(
            totalLines = 120,
            rows = plainRows(120),
            markers = emptyList(),
        )

        val noMarkers = asNoMarkers(state)
        assertEquals(3, noMarkers.gutterDigits)
    }

    @Test
    fun `gutter digits four for thousand lines`() {
        val state = CodeGutterPlanner.plan(
            totalLines = 1200,
            rows = plainRows(1200),
            markers = emptyList(),
        )

        val noMarkers = asNoMarkers(state)
        assertEquals(4, noMarkers.gutterDigits)
    }

    // ---------- 总行数边界 ----------

    @Test
    fun `zero total lines is legal empty no marker state`() {
        val state = CodeGutterPlanner.plan(
            totalLines = 0,
            rows = emptyList(),
            markers = emptyList(),
        )

        val noMarkers = asNoMarkers(state)
        assertEquals(0, noMarkers.rows.size)
        assertEquals(GutterConfig.default.minGutterDigits, noMarkers.gutterDigits)
    }

    @Test
    fun `negative total lines rejected`() {
        val state = CodeGutterPlanner.plan(
            totalLines = -3,
            rows = emptyList(),
            markers = emptyList(),
        )

        val rejected = asRejected(state)
        assertEquals(GutterRejectReason.NEGATIVE_LINE_COUNT, rejected.reason)
        assertTrue(rejected.detail.contains("-3"))
    }

    // ---------- 折行序号非法 ----------

    @Test
    fun `continuation with wrap index zero rejected`() {
        val state = CodeGutterPlanner.plan(
            totalLines = 1,
            rows = listOf(row(1, true, 0)),
            markers = emptyList(),
        )

        val rejected = asRejected(state)
        assertEquals(GutterRejectReason.ILLEGAL_WRAP_INDEX, rejected.reason)
        assertEquals(1, rejected.offendingLine)
    }

    @Test
    fun `non continuation with nonzero wrap index rejected`() {
        val state = CodeGutterPlanner.plan(
            totalLines = 1,
            rows = listOf(row(1, false, 2)),
            markers = emptyList(),
        )

        val rejected = asRejected(state)
        assertEquals(GutterRejectReason.ILLEGAL_WRAP_INDEX, rejected.reason)
    }

    @Test
    fun `continuation without head row rejected`() {
        val state = CodeGutterPlanner.plan(
            totalLines = 1,
            rows = listOf(row(1, true, 1)),
            markers = emptyList(),
        )

        val rejected = asRejected(state)
        assertEquals(GutterRejectReason.ILLEGAL_WRAP_INDEX, rejected.reason)
    }

    @Test
    fun `row beyond total lines rejected`() {
        val state = CodeGutterPlanner.plan(
            totalLines = 2,
            rows = listOf(row(1, false, 0), row(3, false, 0)),
            markers = emptyList(),
        )

        val rejected = asRejected(state)
        assertEquals(GutterRejectReason.ILLEGAL_WRAP_INDEX, rejected.reason)
        assertEquals(3, rejected.offendingLine)
    }

    // ---------- 标记边界 ----------

    @Test
    fun `marker line number below one rejected`() {
        val state = CodeGutterPlanner.plan(
            totalLines = 3,
            rows = plainRows(3),
            markers = listOf(marker(0, GutterMarkerType.BREAKPOINT)),
        )

        val rejected = asRejected(state)
        assertEquals(GutterRejectReason.MARKER_OUT_OF_BOUNDS, rejected.reason)
        assertEquals(0, rejected.offendingLine)
    }

    @Test
    fun `marker line number beyond total lines rejected`() {
        val state = CodeGutterPlanner.plan(
            totalLines = 3,
            rows = plainRows(3),
            markers = listOf(marker(4, GutterMarkerType.HIT)),
        )

        val rejected = asRejected(state)
        assertEquals(GutterRejectReason.MARKER_OUT_OF_BOUNDS, rejected.reason)
        assertEquals(4, rejected.offendingLine)
    }

    @Test
    fun `marker over limit rejected without silent drop`() {
        val config = GutterConfig(minGutterDigits = 3, maxMarkers = 2)
        val state = CodeGutterPlanner.plan(
            totalLines = 5,
            rows = plainRows(5),
            markers = listOf(
                marker(1, GutterMarkerType.BREAKPOINT),
                marker(2, GutterMarkerType.BREAKPOINT),
                marker(3, GutterMarkerType.BREAKPOINT),
            ),
            config = config,
        )

        val rejected = asRejected(state)
        assertEquals(GutterRejectReason.MARKER_LIMIT_EXCEEDED, rejected.reason)
        assertTrue(rejected.detail.contains("3"))
        assertTrue(rejected.detail.contains("2"))
    }

    // ---------- 顺序、幂等与确定性 ----------

    @Test
    fun `markers emitted in stable ascending order`() {
        val state = CodeGutterPlanner.plan(
            totalLines = 9,
            rows = plainRows(9),
            markers = listOf(
                marker(9, GutterMarkerType.HIT),
                marker(2, GutterMarkerType.BREAKPOINT),
                marker(7, GutterMarkerType.ERROR),
            ),
        )

        val laidOut = asLaidOut(state)
        assertEquals(listOf(2, 7, 9), laidOut.markers.keys.toList())
    }

    @Test
    fun `planning is idempotent on repeated call`() {
        val markers = listOf(
            marker(2, GutterMarkerType.BREAKPOINT),
            marker(5, GutterMarkerType.ERROR),
        )
        val first = CodeGutterPlanner.plan(6, plainRows(6), markers)
        val second = CodeGutterPlanner.plan(6, plainRows(6), markers)

        assertEquals(first, second)
    }

    @Test
    fun `shuffled input produces deterministic order`() {
        val first = CodeGutterPlanner.plan(
            totalLines = 9,
            rows = plainRows(9),
            markers = listOf(
                marker(9, GutterMarkerType.HIT),
                marker(2, GutterMarkerType.BREAKPOINT),
                marker(7, GutterMarkerType.ERROR),
                marker(2, GutterMarkerType.HIT),
            ),
        )
        val second = CodeGutterPlanner.plan(
            totalLines = 9,
            rows = plainRows(9),
            markers = listOf(
                marker(2, GutterMarkerType.HIT),
                marker(7, GutterMarkerType.ERROR),
                marker(9, GutterMarkerType.HIT),
                marker(2, GutterMarkerType.BREAKPOINT),
            ),
        )

        assertEquals(first, second)
        assertEquals(listOf(2, 7, 9), asLaidOut(first).markers.keys.toList())
    }

    @Test
    fun `large file sample keeps four digits and ascending markers`() {
        val sampledRows = listOf(
            row(1, false, 0),
            row(5000, false, 0),
            row(9999, false, 0),
        )
        val state = CodeGutterPlanner.plan(
            totalLines = 9999,
            rows = sampledRows,
            markers = listOf(
                marker(9999, GutterMarkerType.ERROR),
                marker(1, GutterMarkerType.BREAKPOINT),
                marker(5000, GutterMarkerType.HIT),
            ),
        )

        val laidOut = asLaidOut(state)
        assertEquals(4, laidOut.gutterDigits)
        assertEquals(listOf(1, 5000, 9999), laidOut.markers.keys.toList())
        assertEquals(GutterMarkerType.ERROR, laidOut.markers[9999]?.type)
    }

    // ---------- 配置与状态机 ----------

    @Test
    fun `invalid config rejected when gutter digits below one`() {
        val badConfig = GutterConfig(minGutterDigits = 0, maxMarkers = 10)
        val state = CodeGutterPlanner.plan(1, plainRows(1), emptyList(), badConfig)

        val rejected = asRejected(state)
        assertEquals(GutterRejectReason.INVALID_CONFIG, rejected.reason)
    }

    @Test
    fun `reset event returns to empty no marker state`() {
        val busy = CodeGutterMachine.reduce(
            CodeGutterMachine.initial(),
            GutterEvent.Plan(2, plainRows(2), listOf(marker(1, GutterMarkerType.BREAKPOINT))),
        )
        assertTrue(busy is CodeGutterState.LaidOut)

        val reset = CodeGutterMachine.reduce(busy, GutterEvent.Reset)
        val noMarkers = asNoMarkers(reset)
        assertTrue(noMarkers.rows.isEmpty())
        assertEquals(GutterConfig.default.minGutterDigits, noMarkers.gutterDigits)
    }

    @Test
    fun `plan event delegates to planner and keeps layout`() {
        val state = CodeGutterMachine.reduce(
            CodeGutterMachine.initial(),
            GutterEvent.Plan(3, plainRows(3), listOf(marker(3, GutterMarkerType.HIT))),
        )

        val laidOut = asLaidOut(state)
        assertEquals(1, laidOut.markers.size)
        assertEquals(GutterMarkerType.HIT, laidOut.markers[3]?.type)
    }
}
