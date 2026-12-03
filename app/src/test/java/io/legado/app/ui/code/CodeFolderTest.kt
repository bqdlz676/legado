package io.legado.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折叠区间分组器单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：单区块、两区块同深度分离、嵌套两深度、跨度不足丢弃、同深度不邻接不合并、行数变化
 * 后剔除失效折叠、行数变化后保留有效折叠、缩进为负拒绝、空行集拒绝、超行数上限拒绝、超
 * 区间上限拒绝、恢复侧区间倒置拒绝、幂等、恢复两次结果一致、大样本抽样、乱序输入确定序、
 * 最小跨度边界、混合折叠态按键保留、状态机事件迁移；断言全部落到具体区间端点 / 深度 /
 * 拒绝类别 / 折叠条数，不做非空类假断言。
 */
class CodeFolderTest {
    private fun fail(message: String): Nothing = throw AssertionError(message)

    private fun line(index: Int, depth: Int): CodeFoldLine = CodeFoldLine(index, depth)

    private fun region(start: Int, end: Int, depth: Int): CodeFoldRegion =
        CodeFoldRegion(start, end, depth)

    private fun asComputed(state: CodeFoldState): CodeFoldState.Computed =
        when (state) {
            is CodeFoldState.Computed -> state
            else -> fail("期望已计算态，实际：$state")
        }

    private fun asRejected(state: CodeFoldState): CodeFoldState.Rejected =
        when (state) {
            is CodeFoldState.Rejected -> state
            else -> fail("期望拒绝态，实际：$state")
        }

    // ---------- 主路径：分组 ----------

    @Test
    fun `single block of equal depth forms one region`() {
        val state = CodeFolder.computeRegions(
            lines = listOf(line(0, 1), line(1, 1), line(2, 1)),
        )

        val computed = asComputed(state)
        assertEquals(1, computed.regions.size)
        assertEquals(region(0, 2, 1), computed.regions[0])
        assertTrue(computed.folded.isEmpty())
        assertEquals(0, computed.foldedCount)
    }

    @Test
    fun `two blocks at same depth stay separate`() {
        val state = CodeFolder.computeRegions(
            lines = listOf(
                line(0, 1), line(1, 1),
                line(2, 0),
                line(3, 1), line(4, 1),
            ),
        )

        val computed = asComputed(state)
        assertEquals(2, computed.regions.size)
        assertEquals(region(0, 1, 1), computed.regions[0])
        assertEquals(region(3, 4, 1), computed.regions[1])
    }

    @Test
    fun `nested two depths produce regions at both levels`() {
        val state = CodeFolder.computeRegions(
            lines = listOf(
                line(0, 0),
                line(1, 1), line(2, 1),
                line(3, 2), line(4, 2),
                line(5, 1),
                line(6, 0),
            ),
        )

        val computed = asComputed(state)
        assertEquals(2, computed.regions.size)
        assertEquals(region(1, 2, 1), computed.regions[0])
        assertEquals(region(3, 4, 2), computed.regions[1])
    }

    @Test
    fun `run below minimum foldable span is dropped`() {
        val limits = CodeFoldLimits(maxLines = 5_000, maxRegions = 512, minFoldableLines = 3)
        val state = CodeFolder.computeRegions(
            lines = listOf(line(0, 1), line(1, 1)),
            limits = limits,
        )

        val computed = asComputed(state)
        assertTrue(computed.regions.isEmpty())
    }

    @Test
    fun `same depth non-adjacent runs are not merged`() {
        val state = CodeFolder.computeRegions(
            lines = listOf(
                line(0, 1), line(1, 1),
                line(2, 2), line(3, 2),
                line(4, 1), line(5, 1),
            ),
        )

        val computed = asComputed(state)
        assertEquals(3, computed.regions.size)
        assertEquals(region(0, 1, 1), computed.regions[0])
        assertEquals(region(2, 3, 2), computed.regions[1])
        assertEquals(region(4, 5, 1), computed.regions[2])
    }

    @Test
    fun `region at exact minimum span kept while shorter run dropped`() {
        val state = CodeFolder.computeRegions(
            lines = listOf(line(0, 1), line(1, 1), line(2, 2)),
        )

        val computed = asComputed(state)
        assertEquals(1, computed.regions.size)
        assertEquals(region(0, 1, 1), computed.regions[0])
    }

    // ---------- 折叠态恢复与失效剔除 ----------

    @Test
    fun `restore drops folded region invalid after line change`() {
        val editedLines = listOf(line(0, 1), line(1, 1), line(2, 1), line(3, 1))
        val previousFolded = setOf(region(0, 4, 1))

        val state = CodeFolder.restore(lines = editedLines, previousFolded = previousFolded)

        val computed = asComputed(state)
        assertEquals(1, computed.regions.size)
        assertTrue(computed.folded.isEmpty())
        assertEquals(0, computed.foldedCount)
    }

    @Test
    fun `restore keeps folded region still valid after unrelated change`() {
        val editedLines = listOf(
            line(0, 1), line(1, 1),
            line(2, 0),
            line(3, 1),
            line(4, 0),
        )
        val previousFolded = setOf(region(0, 1, 1), region(3, 4, 1))

        val state = CodeFolder.restore(lines = editedLines, previousFolded = previousFolded)

        val computed = asComputed(state)
        assertEquals(1, computed.regions.size)
        assertEquals(region(0, 1, 1), computed.regions[0])
        assertEquals(1, computed.folded.size)
        assertEquals(region(0, 1, 1), computed.folded.first())
        assertEquals(1, computed.foldedCount)
    }

    @Test
    fun `restore keeps only matching subset of previous folded`() {
        val currentLines = listOf(
            line(0, 1), line(1, 1),
            line(2, 0),
            line(3, 1), line(4, 1),
        )
        val valid = region(3, 4, 1)
        val stale = region(7, 9, 2)
        val state = CodeFolder.restore(
            lines = currentLines,
            previousFolded = setOf(valid, stale),
        )

        val computed = asComputed(state)
        assertEquals(2, computed.regions.size)
        assertEquals(1, computed.folded.size)
        assertEquals(valid, computed.folded.first())
    }

    @Test
    fun `restore twice yields identical folded set`() {
        val currentLines = listOf(
            line(0, 1), line(1, 1),
            line(2, 0),
            line(3, 1), line(4, 1),
        )
        val previousFolded = setOf(region(0, 1, 1), region(3, 4, 1))

        val first = asComputed(CodeFolder.restore(currentLines, previousFolded))
        val second = asComputed(CodeFolder.restore(currentLines, previousFolded))

        assertEquals(first.regions, second.regions)
        assertEquals(first.folded, second.folded)
        assertEquals(first.foldedCount, second.foldedCount)
        assertEquals(2, first.foldedCount)
    }

    // ---------- 拒绝分支 ----------

    @Test
    fun `empty line set rejected`() {
        val state = CodeFolder.computeRegions(lines = emptyList())

        val rejected = asRejected(state)
        assertEquals(CodeFoldRejectReason.EMPTY_LINES, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `negative indent rejected with offending line`() {
        val state = CodeFolder.computeRegions(
            lines = listOf(line(0, 1), line(1, -1), line(2, 1)),
        )

        val rejected = asRejected(state)
        assertEquals(CodeFoldRejectReason.NEGATIVE_INDENT, rejected.reason)
        assertEquals(1, rejected.offendingLine)
    }

    @Test
    fun `line count above limit rejected`() {
        val limits = CodeFoldLimits(maxLines = 3, maxRegions = 512, minFoldableLines = 2)
        val state = CodeFolder.computeRegions(
            lines = listOf(line(0, 1), line(1, 1), line(2, 1), line(3, 1)),
            limits = limits,
        )

        val rejected = asRejected(state)
        assertEquals(CodeFoldRejectReason.LINE_COUNT_LIMIT_EXCEEDED, rejected.reason)
    }

    @Test
    fun `region count above limit rejected`() {
        val limits = CodeFoldLimits(maxLines = 5_000, maxRegions = 1, minFoldableLines = 2)
        val state = CodeFolder.computeRegions(
            lines = listOf(
                line(0, 1), line(1, 1),
                line(2, 0),
                line(3, 1), line(4, 1),
            ),
            limits = limits,
        )

        val rejected = asRejected(state)
        assertEquals(CodeFoldRejectReason.REGION_COUNT_LIMIT_EXCEEDED, rejected.reason)
    }

    @Test
    fun `reversed previous region rejected in restore`() {
        val state = CodeFolder.restore(
            lines = listOf(line(0, 1), line(1, 1), line(2, 1)),
            previousFolded = setOf(region(3, 1, 1)),
        )

        val rejected = asRejected(state)
        assertEquals(CodeFoldRejectReason.REVERSED, rejected.reason)
        assertEquals(region(3, 1, 1), rejected.offendingRegion)
    }

    // ---------- 确定性 / 幂等 / 大样本 ----------

    @Test
    fun `compute is idempotent on same input`() {
        val lines = listOf(
            line(0, 1), line(1, 1),
            line(2, 0),
            line(3, 2), line(4, 2),
        )

        val first = asComputed(CodeFolder.computeRegions(lines))
        val second = asComputed(CodeFolder.computeRegions(lines))

        assertEquals(first.regions, second.regions)
        assertEquals(2, first.regions.size)
    }

    @Test
    fun `out of order line indices are normalized to ascending start order`() {
        val state = CodeFolder.computeRegions(
            lines = listOf(line(2, 1), line(0, 1), line(1, 1)),
        )

        val computed = asComputed(state)
        assertEquals(1, computed.regions.size)
        assertEquals(region(0, 2, 1), computed.regions[0])
    }

    @Test
    fun `large sample output is deterministic and ascending`() {
        val lines = (0 until 300).map { index ->
            line(index, (index / 2) % 2)
        }

        val first = asComputed(CodeFolder.computeRegions(lines))
        val second = asComputed(CodeFolder.computeRegions(lines))

        assertEquals(first.regions, second.regions)
        assertEquals(150, first.regions.size)
        val starts = first.regions.map { it.startLine }
        assertEquals(starts, starts.sorted())
        assertEquals(0, first.regions.first().startLine)
        assertEquals(299, first.regions.last().endLine)
    }

    // ---------- 状态机事件 ----------

    @Test
    fun `machine compute event produces computed table and reset returns empty`() {
        val event = CodeFoldEvent.Compute(
            lines = listOf(line(0, 1), line(1, 1), line(2, 1)),
        )
        val afterCompute = CodeFoldMachine.reduce(CodeFoldMachine.initial(), event)
        val computed = asComputed(afterCompute)
        assertEquals(1, computed.regions.size)

        val afterReset = CodeFoldMachine.reduce(afterCompute, CodeFoldEvent.Reset)
        val empty = asComputed(afterReset)
        assertTrue(empty.regions.isEmpty())
        assertTrue(empty.folded.isEmpty())
        assertEquals(0, empty.foldedCount)
    }

    @Test
    fun `machine restore event carries retained folded count`() {
        val event = CodeFoldEvent.Restore(
            lines = listOf(line(0, 1), line(1, 1), line(2, 1)),
            previousFolded = setOf(region(0, 2, 1)),
        )
        val state = CodeFoldMachine.reduce(CodeFoldMachine.initial(), event)
        val computed = asComputed(state)
        assertEquals(1, computed.foldedCount)
        assertEquals(region(0, 2, 1), computed.folded.first())
    }
}
