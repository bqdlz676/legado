package io.legado.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 折叠区间决策表回归 pin2（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：阈值常量沿用既有实现，不新增口径；与既有
 * [CodeFolderTest] 的分工：既有件推演分组主路径 / 折叠态失效剔除 / 多数拒绝分支，本件只钉
 * 既有件未钉的默认阈值现值、严格不等号边界、拒绝元数据空位、深度键不匹配、空折叠态恢复、
 * 机器初始空态与拒绝态透传，逐条回源 CodeFolder.kt / CodeFoldState.kt 行号。
 */
class CodePin2FoldContractTest {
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

    // ---------- 默认阈值常量现状（沿用既有实现，不新增口径） ----------

    @Test
    fun `default fold limits pin five thousand lines five twelve regions two min span`() {
        // 被 pin：CodeFoldState.kt:122 DEFAULT_MAX_LINES = 5_000（锚点 CommentDensityState.kt:193 maxLines 5000）
        assertEquals(5_000, CodeFoldLimits.DEFAULT_MAX_LINES)
        // 被 pin：CodeFoldState.kt:133 DEFAULT_MAX_REGIONS = 512（兜底：规格无条目，沿用既有实现，不新增口径）
        assertEquals(512, CodeFoldLimits.DEFAULT_MAX_REGIONS)
        // 被 pin：CodeFoldState.kt:142 DEFAULT_MIN_FOLDABLE_LINES = 2（兜底：规格无条目，沿用既有实现，不新增口径）
        assertEquals(2, CodeFoldLimits.DEFAULT_MIN_FOLDABLE_LINES)
        // 被 pin：CodeFoldState.kt:145-149 default 由上述三常量装配
        assertEquals(CodeFoldLimits.DEFAULT_MAX_LINES, CodeFoldLimits.default.maxLines)
        assertEquals(CodeFoldLimits.DEFAULT_MAX_REGIONS, CodeFoldLimits.default.maxRegions)
        assertEquals(
            CodeFoldLimits.DEFAULT_MIN_FOLDABLE_LINES,
            CodeFoldLimits.default.minFoldableLines,
        )
    }

    // ---------- 严格不等号边界：恰达行数 / 区间上限放行 ----------

    @Test
    fun `line count equal to max lines is accepted`() {
        // 被 pin：CodeFolder.kt:55 判定为 lines.size > limits.maxLines（严格大于，等于上限不拒绝）
        val limits = CodeFoldLimits(maxLines = 3, maxRegions = 512, minFoldableLines = 2)
        val state = CodeFolder.computeRegions(
            lines = listOf(line(0, 1), line(1, 1), line(2, 1)),
            limits = limits,
        )

        val computed = asComputed(state)
        assertEquals(1, computed.regions.size)
        assertEquals(region(0, 2, 1), computed.regions[0])
    }

    @Test
    fun `region count equal to max regions is accepted`() {
        // 被 pin：CodeFolder.kt:78 判定为 kept.size > limits.maxRegions（严格大于，等于上限不拒绝）
        val limits = CodeFoldLimits(maxLines = 5_000, maxRegions = 2, minFoldableLines = 2)
        val state = CodeFolder.computeRegions(
            lines = listOf(
                line(0, 1), line(1, 1),
                line(2, 0),
                line(3, 1), line(4, 1),
            ),
            limits = limits,
        )

        val computed = asComputed(state)
        assertEquals(2, computed.regions.size)
    }

    // ---------- 拒绝元数据：非区间类拒绝不带触发行 / 触发区间 ----------

    @Test
    fun `empty and negative rejects carry only their applicable metadata`() {
        // 被 pin：CodeFoldState.kt:94-95 offendingLine / offendingRegion 非适用维度恒为 null
        val empty = asRejected(CodeFolder.computeRegions(lines = emptyList()))
        assertEquals(CodeFoldRejectReason.EMPTY_LINES, empty.reason)
        assertNull(empty.offendingLine)
        assertNull(empty.offendingRegion)

        val negative = asRejected(
            CodeFolder.computeRegions(lines = listOf(line(0, 1), line(1, -1), line(2, 1))),
        )
        assertEquals(CodeFoldRejectReason.NEGATIVE_INDENT, negative.reason)
        assertEquals(1, negative.offendingLine)
        assertNull(negative.offendingRegion)
    }

    // ---------- 恢复键：起点 / 止点 / 深度全等才保留 ----------

    @Test
    fun `restore drops region whose depth mismatches despite equal endpoints`() {
        // 被 pin：CodeFolder.kt:129 按键全等过滤（it in currentSet），深度不一致即失效剔除
        val currentLines = listOf(line(0, 1), line(1, 1))
        val sameEndpointsOtherDepth = region(0, 1, 2)

        val state = CodeFolder.restore(
            lines = currentLines,
            previousFolded = setOf(sameEndpointsOtherDepth),
        )

        val computed = asComputed(state)
        assertEquals(1, computed.regions.size)
        assertTrue(computed.folded.isEmpty())
        assertEquals(0, computed.foldedCount)
    }

    @Test
    fun `restore with empty previous folded keeps empty folded set`() {
        // 被 pin：CodeFolder.kt:129-134 空折叠集合过滤后仍为空集，折叠条数显式报 0
        val state = CodeFolder.restore(
            lines = listOf(line(0, 1), line(1, 1), line(2, 1)),
            previousFolded = emptySet(),
        )

        val computed = asComputed(state)
        assertEquals(1, computed.regions.size)
        assertTrue(computed.folded.isEmpty())
        assertEquals(0, computed.foldedCount)
    }

    // ---------- 恢复透传：当前行集非法时原样退回拒绝分支 ----------

    @Test
    fun `restore propagates rejected current line set`() {
        // 被 pin：CodeFolder.kt:115-116 computeRegions 落 Rejected 时直接透传，不再比对上一轮折叠
        val state = CodeFolder.restore(
            lines = emptyList(),
            previousFolded = emptySet(),
        )

        val rejected = asRejected(state)
        assertEquals(CodeFoldRejectReason.EMPTY_LINES, rejected.reason)
    }

    // ---------- 状态机：初始空态与拒绝事件透传 ----------

    @Test
    fun `machine initial state is empty computed table`() {
        // 被 pin：CodeFoldState.kt:201-202 initial() 区间表 / 折叠态均为空，折叠条数 0
        val initial = CodeFoldMachine.initial()

        val computed = asComputed(initial)
        assertTrue(computed.regions.isEmpty())
        assertTrue(computed.folded.isEmpty())
        assertEquals(0, computed.foldedCount)
    }

    @Test
    fun `machine restore event propagates rejected state`() {
        // 被 pin：CodeFoldState.kt:215-219 Restore 事件委托 CodeFolder.restore，拒绝分支原样上抛
        val event = CodeFoldEvent.Restore(lines = emptyList(), previousFolded = emptySet())
        val state = CodeFoldMachine.reduce(CodeFoldMachine.initial(), event)

        val rejected = asRejected(state)
        assertEquals(CodeFoldRejectReason.EMPTY_LINES, rejected.reason)
    }

    // ---------- 默认最小跨度：单行行组丢弃 ----------

    @Test
    fun `single line run is dropped under default minimum span`() {
        // 被 pin：CodeFolder.kt:74-76 跨度不足 minFoldableLines 的行组不进区间表；CodeFoldState.kt:142 默认 2
        val state = CodeFolder.computeRegions(lines = listOf(line(0, 1)))

        val computed = asComputed(state)
        assertTrue(computed.regions.isEmpty())
    }
}
