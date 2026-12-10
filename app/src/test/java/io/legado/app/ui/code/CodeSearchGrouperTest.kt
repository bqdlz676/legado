package io.legado.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 代码搜索命中分组与跳转器单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：单文件多命中、多文件分组、组数计数、总命中计数、组内行号升序、同行列号升序、
 * 组间文件路径升序、跨组下一条、跨组上一条、组内移动不跨组、首条上边界、末条下边界、
 * 空集拒绝、路径空白拒绝、行号 0 / 负拒绝、列号 0 / 负拒绝、命中数超上限拒绝、片段超长拒绝、
 * 幂等、乱序确定序、空态首落点、状态机分组 / 下一条 / 复位迁移；断言全部落到具体文件、行号、
 * 列号、跨组标志 / 拒绝类别，不做非空类假断言。
 */
class CodeSearchGrouperTest {
    private fun fail(message: String): Nothing = throw AssertionError(message)

    private fun hit(file: String, line: Int, column: Int, snippet: String = "snippet"): SearchHit =
        SearchHit(filePath = file, line = line, column = column, snippet = snippet)

    private fun asGrouped(state: CodeSearchState): CodeSearchState.Grouped =
        when (state) {
            is CodeSearchState.Grouped -> state
            else -> fail("期望已分组态，实际：$state")
        }

    private fun asJumped(state: CodeSearchState): CodeSearchState.Jumped =
        when (state) {
            is CodeSearchState.Jumped -> state
            else -> fail("期望已跳转态，实际：$state")
        }

    private fun asBoundary(state: CodeSearchState): CodeSearchState.Boundary =
        when (state) {
            is CodeSearchState.Boundary -> state
            else -> fail("期望边界态，实际：$state")
        }

    private fun asRejected(state: CodeSearchState): CodeSearchState.Rejected =
        when (state) {
            is CodeSearchState.Rejected -> state
            else -> fail("期望拒绝态，实际：$state")
        }

    /** 三文件夹具：a.kt 三条、b.kt 一条、c.kt 一条；扁平序按文件路径 + 行号 + 列号固定。 */
    private fun fixture(): List<SearchHit> = listOf(
        hit("a.kt", 3, 1),
        hit("c.kt", 1, 1),
        hit("a.kt", 1, 2),
        hit("b.kt", 2, 1),
        hit("a.kt", 3, 5),
    )

    // ---------- 主路径：分组与计数 ----------

    @Test
    fun `single file multiple hits group into one group`() {
        val state = CodeSearchGrouper.group(
            listOf(hit("a.kt", 3, 1), hit("a.kt", 1, 2), hit("a.kt", 3, 5)),
        )

        val grouped = asGrouped(state)
        assertEquals(1, grouped.groupCount)
        assertEquals(3, grouped.totalHits)
        assertEquals("a.kt", grouped.groups[0].filePath)
        assertEquals(3, grouped.groups[0].count)
    }

    @Test
    fun `multiple files split into one group per file`() {
        val state = CodeSearchGrouper.group(fixture())

        val grouped = asGrouped(state)
        assertEquals(3, grouped.groupCount)
        assertEquals(listOf("a.kt", "b.kt", "c.kt"), grouped.groups.map { it.filePath })
    }

    @Test
    fun `group count counts distinct file paths`() {
        val state = CodeSearchGrouper.group(
            listOf(hit("x.kt", 1, 1), hit("y.kt", 1, 1), hit("x.kt", 2, 1), hit("z.kt", 1, 1)),
        )

        val grouped = asGrouped(state)
        assertEquals(3, grouped.groupCount)
    }

    @Test
    fun `total hit count sums across groups`() {
        val state = CodeSearchGrouper.group(fixture())

        val grouped = asGrouped(state)
        assertEquals(5, grouped.totalHits)
        assertEquals(grouped.totalHits, grouped.groups.sumOf { it.count })
    }

    @Test
    fun `hits within group are sorted by line ascending`() {
        val state = CodeSearchGrouper.group(
            listOf(hit("a.kt", 9, 1), hit("a.kt", 2, 1), hit("a.kt", 5, 1)),
        )

        val grouped = asGrouped(state)
        assertEquals(listOf(2, 5, 9), grouped.groups[0].hits.map { it.line })
    }

    @Test
    fun `same line hits are sorted by column ascending`() {
        val state = CodeSearchGrouper.group(
            listOf(hit("a.kt", 3, 8), hit("a.kt", 3, 1), hit("a.kt", 3, 4)),
        )

        val grouped = asGrouped(state)
        assertEquals(listOf(1, 4, 8), grouped.groups[0].hits.map { it.column })
    }

    @Test
    fun `groups are ordered by file path ascending`() {
        val state = CodeSearchGrouper.group(
            listOf(hit("zeta.kt", 1, 1), hit("alpha.kt", 1, 1), hit("mid.kt", 1, 1)),
        )

        val grouped = asGrouped(state)
        assertEquals(listOf("alpha.kt", "mid.kt", "zeta.kt"), grouped.groups.map { it.filePath })
    }

    // ---------- 导航：跨组与组内 ----------

    @Test
    fun `next crosses into next file group and flags crossed group`() {
        val grouped = asGrouped(CodeSearchGrouper.group(fixture()))
        val current = hit("a.kt", 3, 5)

        val jumped = asJumped(CodeSearchGrouper.next(grouped.groups, current))
        assertEquals("b.kt", jumped.target.filePath)
        assertEquals(2, jumped.target.line)
        assertTrue(jumped.crossedGroup)
    }

    @Test
    fun `previous crosses into previous file group and flags crossed group`() {
        val grouped = asGrouped(CodeSearchGrouper.group(fixture()))
        val current = hit("b.kt", 2, 1)

        val jumped = asJumped(CodeSearchGrouper.previous(grouped.groups, current))
        assertEquals("a.kt", jumped.target.filePath)
        assertEquals(3, jumped.target.line)
        assertEquals(5, jumped.target.column)
        assertTrue(jumped.crossedGroup)
    }

    @Test
    fun `next within same group does not flag crossed group`() {
        val grouped = asGrouped(CodeSearchGrouper.group(fixture()))
        val current = hit("a.kt", 1, 2)

        val jumped = asJumped(CodeSearchGrouper.next(grouped.groups, current))
        assertEquals("a.kt", jumped.target.filePath)
        assertEquals(3, jumped.target.line)
        assertFalse(jumped.crossedGroup)
    }

    @Test
    fun `next from no current lands on first hit`() {
        val grouped = asGrouped(CodeSearchGrouper.group(fixture()))

        val jumped = asJumped(CodeSearchGrouper.next(grouped.groups, current = null))
        assertEquals("a.kt", jumped.target.filePath)
        assertEquals(1, jumped.target.line)
        assertFalse(jumped.crossedGroup)
    }

    // ---------- 边界：不环绕 ----------

    @Test
    fun `previous at first hit reports first boundary without wrapping`() {
        val grouped = asGrouped(CodeSearchGrouper.group(fixture()))
        val current = hit("a.kt", 1, 2)

        val boundary = asBoundary(CodeSearchGrouper.previous(grouped.groups, current))
        assertEquals(BoundaryEdge.FIRST, boundary.edge)
        assertEquals(NavDirection.PREVIOUS, boundary.direction)
        assertEquals(current, boundary.current)
    }

    @Test
    fun `next at last hit reports last boundary without wrapping`() {
        val grouped = asGrouped(CodeSearchGrouper.group(fixture()))
        val current = hit("c.kt", 1, 1)

        val boundary = asBoundary(CodeSearchGrouper.next(grouped.groups, current))
        assertEquals(BoundaryEdge.LAST, boundary.edge)
        assertEquals(NavDirection.NEXT, boundary.direction)
        assertEquals(current, boundary.current)
    }

    // ---------- 拒绝分支 ----------

    @Test
    fun `empty hit list is rejected`() {
        val rejected = asRejected(CodeSearchGrouper.group(emptyList()))
        assertEquals(SearchRejectReason.EMPTY_HITS, rejected.reason)
    }

    @Test
    fun `blank file path is rejected`() {
        val state = CodeSearchGrouper.group(listOf(hit("   ", 1, 1)))

        val rejected = asRejected(state)
        assertEquals(SearchRejectReason.BLANK_FILE_PATH, rejected.reason)
        assertEquals("   ", rejected.offendingHit?.filePath)
    }

    @Test
    fun `line zero is rejected`() {
        val state = CodeSearchGrouper.group(listOf(hit("a.kt", 0, 1)))

        val rejected = asRejected(state)
        assertEquals(SearchRejectReason.NON_POSITIVE_LINE, rejected.reason)
    }

    @Test
    fun `negative line is rejected`() {
        val state = CodeSearchGrouper.group(listOf(hit("a.kt", -3, 1)))

        val rejected = asRejected(state)
        assertEquals(SearchRejectReason.NON_POSITIVE_LINE, rejected.reason)
    }

    @Test
    fun `negative column is rejected`() {
        val state = CodeSearchGrouper.group(listOf(hit("a.kt", 1, -2)))

        val rejected = asRejected(state)
        assertEquals(SearchRejectReason.NON_POSITIVE_COLUMN, rejected.reason)
    }

    @Test
    fun `column zero is rejected`() {
        val state = CodeSearchGrouper.group(listOf(hit("a.kt", 1, 0)))

        val rejected = asRejected(state)
        assertEquals(SearchRejectReason.NON_POSITIVE_COLUMN, rejected.reason)
    }

    @Test
    fun `hit count over limit is rejected without trimming`() {
        val limits = CodeSearchLimits(maxHits = 2, maxSnippetLength = 80)
        val state = CodeSearchGrouper.group(
            listOf(hit("a.kt", 1, 1), hit("b.kt", 1, 1), hit("c.kt", 1, 1)),
            limits,
        )

        val rejected = asRejected(state)
        assertEquals(SearchRejectReason.HIT_LIMIT_EXCEEDED, rejected.reason)
    }

    @Test
    fun `snippet longer than limit is rejected without truncation`() {
        val limits = CodeSearchLimits(maxHits = 1_024, maxSnippetLength = 2)
        val state = CodeSearchGrouper.group(
            listOf(hit("a.kt", 1, 1, snippet = "abc")),
            limits,
        )

        val rejected = asRejected(state)
        assertEquals(SearchRejectReason.SNIPPET_TOO_LONG, rejected.reason)
    }

    // ---------- 序、幂等与确定性 ----------

    @Test
    fun `grouping the same input twice is idempotent`() {
        val first = asGrouped(CodeSearchGrouper.group(fixture()))
        val second = asGrouped(CodeSearchGrouper.group(flatten(first.groups)))

        assertEquals(first.groups, second.groups)
        assertEquals(first.groupCount, second.groupCount)
        assertEquals(first.totalHits, second.totalHits)
    }

    @Test
    fun `same hits in different input order yield identical result`() {
        val hitsA = fixture()
        val hitsB = hitsA.reversed()

        assertEquals(CodeSearchGrouper.group(hitsA), CodeSearchGrouper.group(hitsB))
    }

    @Test
    fun `large sample stays grouped and ordered within and across groups`() {
        val hits = buildList {
            repeat(3) { file ->
                repeat(20) { i ->
                    add(hit("f$file.kt", line = 20 - i, column = 1))
                }
            }
        }
        val grouped = asGrouped(CodeSearchGrouper.group(hits))

        assertEquals(3, grouped.groupCount)
        assertEquals(60, grouped.totalHits)
        grouped.groups.forEach { group ->
            val lines = group.hits.map { it.line }
            assertEquals(lines, lines.sorted())
        }
    }

    // ---------- 状态机事件迁移 ----------

    @Test
    fun `machine group event delegates to grouper`() {
        val state = CodeSearchMachine.reduce(
            CodeSearchMachine.initial(),
            CodeSearchEvent.Group(fixture()),
        )

        val grouped = asGrouped(state)
        assertEquals(3, grouped.groupCount)
        assertEquals(5, grouped.totalHits)
    }

    @Test
    fun `machine move next after grouping jumps to first hit`() {
        val grouped = CodeSearchMachine.reduce(
            CodeSearchMachine.initial(),
            CodeSearchEvent.Group(fixture()),
        )
        val jumped = CodeSearchMachine.reduce(grouped, CodeSearchEvent.MoveNext)

        val result = asJumped(jumped)
        assertEquals("a.kt", result.target.filePath)
        assertEquals(1, result.target.line)
    }

    @Test
    fun `machine reset returns to empty grouped state`() {
        val busy = CodeSearchMachine.reduce(
            CodeSearchMachine.initial(),
            CodeSearchEvent.Group(fixture()),
        )
        val reset = CodeSearchMachine.reduce(busy, CodeSearchEvent.Reset)

        val grouped = asGrouped(reset)
        assertEquals(0, grouped.groupCount)
        assertEquals(0, grouped.totalHits)
        assertTrue(grouped.groups.isEmpty())
        assertEquals(CodeSearchMachine.initial(), reset)
    }

    private fun flatten(groups: List<SearchHitGroup>): List<SearchHit> =
        groups.flatMap { it.hits }
}
