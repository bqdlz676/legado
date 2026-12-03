package io.legado.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 代码搜索命中分组与跳转器决策表回归 pin（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：阈值常量沿用既有实现，不新增口径；与既有
 * [CodeSearchGrouperTest] 的分工：既有件推演分组 / 跳转 / 拒绝主路径行为，本件只钉状态件
 * 常量现值、严格不等号边界、空快照导航、未知落点导航与跨组标志决策，逐条回源
 * app/src/main/java/io/legado/app/ui/code/CodeSearchGrouper.kt 与 CodeSearchState.kt 行号。
 */
class CodePinSearchContractTest {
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

    /** 三文件夹具：a.kt 两条、b.kt 一条、c.kt 一条；扁平序按文件路径 + 行号 + 列号固定。 */
    private fun fixture(): List<SearchHit> = listOf(
        hit("a.kt", 3, 1),
        hit("c.kt", 1, 1),
        hit("a.kt", 1, 2),
        hit("b.kt", 2, 1),
    )

    // ---------- 阈值常量现状（沿用既有实现，不新增口径） ----------

    @Test
    fun `default limits pin one thousand twenty four hits and eighty snippet chars`() {
        // 被 pin：CodeSearchState.kt:183 DEFAULT_MAX_HITS = 1_024（兜底：规格无条目，沿用既有实现，不新增口径）
        assertEquals(1_024, CodeSearchLimits.DEFAULT_MAX_HITS)
        // 被 pin：CodeSearchState.kt:193 DEFAULT_MAX_SNIPPET_LENGTH = 80（锚 SearchSnippetBuilder.kt:38 同档）
        assertEquals(80, CodeSearchLimits.DEFAULT_MAX_SNIPPET_LENGTH)
        // 被 pin：CodeSearchState.kt:196-199 default 由上述两常量装配
        assertEquals(CodeSearchLimits.DEFAULT_MAX_HITS, CodeSearchLimits.default.maxHits)
        assertEquals(CodeSearchLimits.DEFAULT_MAX_SNIPPET_LENGTH, CodeSearchLimits.default.maxSnippetLength)
    }

    // ---------- 严格不等号边界：恰达上限放行 ----------

    @Test
    fun `hit count equal to limit is accepted without rejection`() {
        // 被 pin：CodeSearchGrouper.kt:44 判定为 hits.size > limits.maxHits（严格大于，等于上限不拒绝）
        val limits = CodeSearchLimits(maxHits = 2, maxSnippetLength = 80)
        val state = CodeSearchGrouper.group(
            listOf(hit("a.kt", 1, 1), hit("b.kt", 1, 1)),
            limits,
        )

        val grouped = asGrouped(state)
        assertEquals(2, grouped.totalHits)
    }

    @Test
    fun `snippet length equal to limit is accepted without truncation`() {
        // 被 pin：CodeSearchGrouper.kt:68 判定为 snippet.length > limits.maxSnippetLength（严格大于，等长不拒绝）
        val limits = CodeSearchLimits(maxHits = 1_024, maxSnippetLength = 3)
        val state = CodeSearchGrouper.group(
            listOf(hit("a.kt", 1, 1, snippet = "abc")),
            limits,
        )

        val grouped = asGrouped(state)
        assertEquals("abc", grouped.groups[0].hits[0].snippet)
    }

    // ---------- 空快照导航（既有件未钉） ----------

    @Test
    fun `next on empty group snapshot reports last boundary with null current`() {
        // 被 pin：CodeSearchGrouper.kt:102-108 扁平序列为空时下一条落 Boundary(LAST, NEXT)，current 为 null
        val boundary = asBoundary(CodeSearchGrouper.next(emptyList(), current = null))

        assertEquals(BoundaryEdge.LAST, boundary.edge)
        assertEquals(NavDirection.NEXT, boundary.direction)
        assertNull(boundary.current)
        assertTrue(boundary.groups.isEmpty())
    }

    @Test
    fun `previous on empty group snapshot reports first boundary with null current`() {
        // 被 pin：CodeSearchGrouper.kt:135-141 扁平序列为空时上一条落 Boundary(FIRST, PREVIOUS)，current 为 null
        val boundary = asBoundary(CodeSearchGrouper.previous(emptyList(), current = null))

        assertEquals(BoundaryEdge.FIRST, boundary.edge)
        assertEquals(NavDirection.PREVIOUS, boundary.direction)
        assertNull(boundary.current)
        assertTrue(boundary.groups.isEmpty())
    }

    // ---------- 未知落点导航（既有件仅钉 null 落点） ----------

    @Test
    fun `next with unknown current lands on first hit`() {
        // 被 pin：CodeSearchGrouper.kt:110-112 indexOf < 0 时下一条跳到扁平序列首条
        val grouped = asGrouped(CodeSearchGrouper.group(fixture()))
        val unknown = hit("zz.kt", 9, 9)

        val jumped = asJumped(CodeSearchGrouper.next(grouped.groups, unknown))
        assertEquals("a.kt", jumped.target.filePath)
        assertEquals(1, jumped.target.line)
        assertEquals(2, jumped.target.column)
    }

    @Test
    fun `previous with unknown current lands on last hit`() {
        // 被 pin：CodeSearchGrouper.kt:143-145 indexOf < 0 时上一条跳到扁平序列末条
        val grouped = asGrouped(CodeSearchGrouper.group(fixture()))
        val unknown = hit("zz.kt", 9, 9)

        val jumped = asJumped(CodeSearchGrouper.previous(grouped.groups, unknown))
        assertEquals("c.kt", jumped.target.filePath)
        assertEquals(1, jumped.target.line)
    }

    @Test
    fun `unknown current from another file flags crossed group`() {
        // 被 pin：CodeSearchGrouper.kt:170 crossedGroup = current != null && target.filePath != current.filePath
        val grouped = asGrouped(CodeSearchGrouper.group(fixture()))
        val unknown = hit("zz.kt", 9, 9)

        val jumped = asJumped(CodeSearchGrouper.next(grouped.groups, unknown))
        assertTrue(jumped.crossedGroup)
    }

    // ---------- 确定序（显式比较器现状） ----------

    @Test
    fun `same hits in reverse input order yield identical grouped snapshot`() {
        // 被 pin：CodeSearchGrouper.kt:178-179 比较器先按行号再按列号，输出序与输入遍历序无关
        val hitsA = fixture()
        val hitsB = hitsA.reversed()

        val stateA = CodeSearchGrouper.group(hitsA)
        val stateB = CodeSearchGrouper.group(hitsB)
        assertEquals(stateA, stateB)

        val grouped = asGrouped(stateA)
        assertEquals(listOf("a.kt", "b.kt", "c.kt"), grouped.groups.map { it.filePath })
        assertEquals(listOf(1, 3), grouped.groups[0].hits.map { it.line })
    }
}
