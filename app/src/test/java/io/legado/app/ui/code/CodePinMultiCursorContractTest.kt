package io.legado.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 落文 · 多光标选区合并器决策表回归 pin（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：阈值常量沿用既有实现，不新增口径；与既有
 * [MultiCursorMergerTest] 的分工：既有件推演相交 / 相接 / 链式合并主路径行为，本件只钉
 * 阈值常量现值、严格不等号边界、半开区间端点口径、拒绝分支序位、合并次数账目与显式比较器现状，
 * 逐条回源 app/src/main/java/io/legado/app/ui/code/MultiCursorMerger.kt 与 MultiCursorState.kt 行号。
 */
class CodePinMultiCursorContractTest {
    private fun fail(message: String): Nothing = throw AssertionError(message)

    private fun sel(start: Int, end: Int): TextSelection = TextSelection(start, end)

    private fun asMerged(state: MultiCursorState): MultiCursorState.Merged =
        when (state) {
            is MultiCursorState.Merged -> state
            else -> fail("期望已合并态，实际：$state")
        }

    private fun asUnmerged(state: MultiCursorState): MultiCursorState.Unmerged =
        when (state) {
            is MultiCursorState.Unmerged -> state
            else -> fail("期望无需合并态，实际：$state")
        }

    private fun asRejected(state: MultiCursorState): MultiCursorState.Rejected =
        when (state) {
            is MultiCursorState.Rejected -> state
            else -> fail("期望拒绝态，实际：$state")
        }

    // ---------- 阈值常量现状（沿用既有实现，不新增口径） ----------

    @Test
    fun `default limits pin one hundred twenty eight selections and twelve thousand text length`() {
        // 被 pin：MultiCursorState.kt:119 DEFAULT_MAX_SELECTIONS = 128（兜底：规格无条目，沿用既有实现，不新增口径）
        assertEquals(128, MultiCursorLimits.DEFAULT_MAX_SELECTIONS)
        // 被 pin：MultiCursorState.kt:128 DEFAULT_MAX_TEXT_LENGTH = 12_000（锚 EditSafety.kt:9 同档）
        assertEquals(12_000, MultiCursorLimits.DEFAULT_MAX_TEXT_LENGTH)
        // 被 pin：MultiCursorState.kt:131-134 default 由上述两常量装配
        assertEquals(MultiCursorLimits.DEFAULT_MAX_SELECTIONS, MultiCursorLimits.default.maxSelections)
        assertEquals(MultiCursorLimits.DEFAULT_MAX_TEXT_LENGTH, MultiCursorLimits.default.maxTextLength)
    }

    // ---------- 严格不等号边界：恰达上限放行 ----------

    @Test
    fun `selection count equal to limit is accepted without trimming`() {
        // 被 pin：MultiCursorMerger.kt:49 判定为 selections.size > limits.maxSelections（严格大于，等于上限不拒绝）
        val limits = MultiCursorLimits(maxSelections = 2, maxTextLength = 12_000)
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(0, 1), sel(3, 4)),
            textLength = 10,
            limits = limits,
        )

        val unmerged = asUnmerged(state)
        assertEquals(2, unmerged.selections.size)
    }

    @Test
    fun `text length equal to limit is accepted`() {
        // 被 pin：MultiCursorMerger.kt:43 判定为 textLength > limits.maxTextLength（严格大于，等长不拒绝）
        val limits = MultiCursorLimits(maxSelections = 128, maxTextLength = 10)
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(0, 10)),
            textLength = 10,
            limits = limits,
        )

        val unmerged = asUnmerged(state)
        assertEquals(sel(0, 10), unmerged.selections[0])
    }

    // ---------- 半开区间端点口径：止点等于文档长度合法 ----------

    @Test
    fun `end equal to text length is a legal half-open bound`() {
        // 被 pin：MultiCursorMerger.kt:61 越界判定为 end > textLength（止点 = 文档长度属合法，不含端点）
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(2, 10)),
            textLength = 10,
        )

        val unmerged = asUnmerged(state)
        assertEquals(sel(2, 10), unmerged.selections[0])
    }

    @Test
    fun `zero-width caret at document end is legal`() {
        // 被 pin：MultiCursorMerger.kt:60 仅 start > end 算倒置；start == end 零宽光标合法（:61 端点不越界）
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(10, 10)),
            textLength = 10,
        )

        val unmerged = asUnmerged(state)
        assertEquals(sel(10, 10), unmerged.selections[0])
    }

    // ---------- 拒绝分支序位：倒置先于越界裁决 ----------

    @Test
    fun `reversed selection is rejected before out-of-bounds reason`() {
        // 被 pin：MultiCursorMerger.kt:60 先算 reversed；:62-74 when 倒置分支先于越界分支返回 REVERSED
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(-1, -3)),
            textLength = 10,
        )

        val rejected = asRejected(state)
        assertEquals(SelectionRejectReason.REVERSED, rejected.reason)
        assertEquals(sel(-1, -3), rejected.offendingSelection)
    }

    // ---------- 合并次数账目：并入组数 = 输入条数 − 输出组数 ----------

    @Test
    fun `merge count records one entry per absorbed group`() {
        // 被 pin：MultiCursorMerger.kt:79 mergeCount 归零；:92 每并入既有组记一次；:99 Merged 携带次数
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(0, 2), sel(1, 3), sel(2, 6)),
            textLength = 10,
        )

        val merged = asMerged(state)
        assertEquals(1, merged.selections.size)
        assertEquals(sel(0, 6), merged.selections[0])
        assertEquals(2, merged.mergeCount)
        assertEquals(3, merged.selections.size + merged.mergeCount)
    }

    // ---------- 确定序：显式比较器先起点后止点 ----------

    @Test
    fun `scrambled selections emitted in start then end ascending order`() {
        // 被 pin：MultiCursorMerger.kt:107-108 比较器先按起点升序、同起点按止点升序，与输入遍历序无关
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(7, 9), sel(0, 2), sel(0, 1)),
            textLength = 10,
        )

        val unmerged = asUnmerged(state)
        assertEquals(listOf(sel(0, 1), sel(0, 2), sel(7, 9)), unmerged.selections)
    }
}
