package io.legado.app.ui.annotate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB295 · 批注列表单选 / 多选互斥判定单测（纯 JVM，只用 org.junit，不触 Android / Compose 运行时）。
 *
 * 覆盖口径：初始态、载入全集定序与交集剪除、空白标识拒绝、去重、单选取替、多选累积、未知 /
 * 空白 / 重复 / 缺席取消 / 超上限拒绝、翻转双向、模式非法识别码拒绝、进多选保留与进单选清空、
 * 空全集全选 / 反选拒绝、全选与反选多选定集、单选批量保留首条、删除移出全集与选择集、删空落
 * 活跃空集、未在册删除按差集处理、拒绝态吸收后续事件、序列归约、模式识别码别名、选择集确定序、
 * 上限常量为正。断言全部针对真实裁决结果，不断言恒真。
 */
class AnnotationSelectionResolverTest {

    private fun activeOf(
        mode: AnnotationSelectionMode = AnnotationSelectionMode.SINGLE,
        items: List<String> = emptyList(),
        selected: Set<String> = emptySet(),
    ): AnnotationSelectionState.Active = AnnotationSelectionState.Active(
        mode = mode,
        items = items,
        selected = selected,
    )

    private fun reduce(
        state: AnnotationSelectionState,
        event: AnnotationSelectionEvent,
    ): AnnotationSelectionState = AnnotationSelectionResolver.reduce(state, event)

    private fun rejectedReason(state: AnnotationSelectionState): AnnotationSelectionRejectReason {
        assertTrue("应落拒绝态，实际 $state", state is AnnotationSelectionState.Rejected)
        return (state as AnnotationSelectionState.Rejected).reason
    }

    private fun activeOf(state: AnnotationSelectionState): AnnotationSelectionState.Active {
        assertTrue("应落活跃态，实际 $state", state is AnnotationSelectionState.Active)
        return state as AnnotationSelectionState.Active
    }

    // —— 初始态与载入全集 ——

    @Test
    fun `initial is single mode with empty universe and empty selection`() {
        val state = AnnotationSelectionResolver.initial()
        val active = activeOf(state)
        assertEquals(AnnotationSelectionMode.SINGLE, active.mode)
        assertTrue(active.items.isEmpty())
        assertTrue(active.selected.isEmpty())
    }

    @Test
    fun `load items sorts universe and prunes selection to intersection`() {
        val prior = activeOf(
            mode = AnnotationSelectionMode.MULTI,
            items = listOf("b", "a", "c"),
            selected = setOf("a", "x"),
        )
        val state = reduce(prior, AnnotationSelectionEvent.LoadItems(listOf("c", "a", "b")))
        val active = activeOf(state)
        assertEquals(listOf("a", "b", "c"), active.items)
        assertEquals(setOf("a"), active.selected)
    }

    @Test
    fun `load items rejects blank identifier and keeps prior snapshot`() {
        val prior = activeOf(items = listOf("a"), selected = setOf("a"))
        val state = reduce(prior, AnnotationSelectionEvent.LoadItems(listOf("a", "  ")))
        assertEquals(AnnotationSelectionRejectReason.UNKNOWN_ID, rejectedReason(state))
    }

    @Test
    fun `load items deduplicates repeated identifiers`() {
        val state = reduce(
            AnnotationSelectionResolver.initial(),
            AnnotationSelectionEvent.LoadItems(listOf("a", "a", "b")),
        )
        assertEquals(listOf("a", "b"), activeOf(state).items)
    }

    // —— 选中与取替 ——

    @Test
    fun `select in single mode replaces prior selection`() {
        val prior = activeOf(items = listOf("a", "b"), selected = setOf("a"))
        val state = reduce(prior, AnnotationSelectionEvent.Select("b"))
        assertEquals(setOf("b"), activeOf(state).selected)
    }

    @Test
    fun `select unknown id rejected as unknown id`() {
        val prior = activeOf(items = listOf("a"), selected = setOf("a"))
        val state = reduce(prior, AnnotationSelectionEvent.Select("z"))
        assertEquals(AnnotationSelectionRejectReason.UNKNOWN_ID, rejectedReason(state))
    }

    @Test
    fun `select blank id rejected as unknown id`() {
        val prior = activeOf(items = listOf("a"), selected = setOf("a"))
        val state = reduce(prior, AnnotationSelectionEvent.Select("   "))
        assertEquals(AnnotationSelectionRejectReason.UNKNOWN_ID, rejectedReason(state))
    }

    @Test
    fun `duplicate select rejected as duplicate selection`() {
        val prior = activeOf(items = listOf("a", "b"), selected = setOf("a"))
        val state = reduce(prior, AnnotationSelectionEvent.Select("a"))
        assertEquals(AnnotationSelectionRejectReason.DUPLICATE_SELECTION, rejectedReason(state))
    }

    @Test
    fun `select in multi mode accumulates existing selection`() {
        val prior = activeOf(
            mode = AnnotationSelectionMode.MULTI,
            items = listOf("a", "b"),
            selected = setOf("a"),
        )
        val state = reduce(prior, AnnotationSelectionEvent.Select("b"))
        assertEquals(setOf("a", "b"), activeOf(state).selected)
    }

    @Test
    fun `select beyond limit rejected as over limit`() {
        val items = (1..AnnotationSelectionLimits.MAX_SELECTION_SIZE + 1).map { "item-$it" }
        val prior = activeOf(
            mode = AnnotationSelectionMode.MULTI,
            items = items,
            selected = items.take(AnnotationSelectionLimits.MAX_SELECTION_SIZE).toSet(),
        )
        val state = reduce(prior, AnnotationSelectionEvent.Select(items.last()))
        assertEquals(AnnotationSelectionRejectReason.OVER_LIMIT, rejectedReason(state))
    }

    // —— 取消选中与翻转 ——

    @Test
    fun `deselect present id removes it from selection`() {
        val prior = activeOf(
            mode = AnnotationSelectionMode.MULTI,
            items = listOf("a", "b"),
            selected = setOf("a", "b"),
        )
        val state = reduce(prior, AnnotationSelectionEvent.Deselect("a"))
        assertEquals(setOf("b"), activeOf(state).selected)
    }

    @Test
    fun `deselect absent id rejected as absent selection`() {
        val prior = activeOf(items = listOf("a", "b"), selected = setOf("a"))
        val state = reduce(prior, AnnotationSelectionEvent.Deselect("b"))
        assertEquals(AnnotationSelectionRejectReason.ABSENT_SELECTION, rejectedReason(state))
    }

    @Test
    fun `deselect unknown id rejected as unknown id`() {
        val prior = activeOf(items = listOf("a"), selected = setOf("a"))
        val state = reduce(prior, AnnotationSelectionEvent.Deselect("z"))
        assertEquals(AnnotationSelectionRejectReason.UNKNOWN_ID, rejectedReason(state))
    }

    @Test
    fun `toggle present id deselects and toggle absent id selects`() {
        val prior = activeOf(
            mode = AnnotationSelectionMode.MULTI,
            items = listOf("a", "b"),
            selected = setOf("a"),
        )
        val afterOff = reduce(prior, AnnotationSelectionEvent.Toggle("a"))
        assertTrue(activeOf(afterOff).selected.isEmpty())
        val afterOn = reduce(afterOff, AnnotationSelectionEvent.Toggle("b"))
        assertEquals(setOf("b"), activeOf(afterOn).selected)
    }

    // —— 模式切换 ——

    @Test
    fun `enter mode with blank code rejected as invalid mode`() {
        val prior = activeOf(items = listOf("a"))
        val state = reduce(prior, AnnotationSelectionEvent.EnterMode(""))
        assertEquals(AnnotationSelectionRejectReason.INVALID_MODE, rejectedReason(state))
    }

    @Test
    fun `enter mode with garbage code rejected as invalid mode`() {
        val prior = activeOf(items = listOf("a"))
        val state = reduce(prior, AnnotationSelectionEvent.EnterMode("grid"))
        assertEquals(AnnotationSelectionRejectReason.INVALID_MODE, rejectedReason(state))
    }

    @Test
    fun `enter multi from single keeps existing selection`() {
        val prior = activeOf(items = listOf("a", "b"), selected = setOf("a"))
        val state = reduce(prior, AnnotationSelectionEvent.EnterMode("multi"))
        val active = activeOf(state)
        assertEquals(AnnotationSelectionMode.MULTI, active.mode)
        assertEquals(setOf("a"), active.selected)
    }

    @Test
    fun `enter single from multi clears existing selection`() {
        val prior = activeOf(
            mode = AnnotationSelectionMode.MULTI,
            items = listOf("a", "b"),
            selected = setOf("a", "b"),
        )
        val state = reduce(prior, AnnotationSelectionEvent.EnterMode("single"))
        assertTrue(activeOf(state).selected.isEmpty())
    }

    @Test
    fun `enter same mode stays idempotent`() {
        val prior = activeOf(
            mode = AnnotationSelectionMode.MULTI,
            items = listOf("a"),
            selected = setOf("a"),
        )
        val state = reduce(prior, AnnotationSelectionEvent.EnterMode("multi"))
        assertEquals(prior, state)
    }

    // —— 全选与反选 ——

    @Test
    fun `select all on empty universe rejected as empty universe`() {
        val state = reduce(AnnotationSelectionResolver.initial(), AnnotationSelectionEvent.SelectAll)
        assertEquals(AnnotationSelectionRejectReason.EMPTY_UNIVERSE, rejectedReason(state))
    }

    @Test
    fun `select all in multi selects whole universe`() {
        val prior = activeOf(
            mode = AnnotationSelectionMode.MULTI,
            items = listOf("a", "b", "c"),
            selected = setOf("a"),
        )
        val state = reduce(prior, AnnotationSelectionEvent.SelectAll)
        assertEquals(setOf("a", "b", "c"), activeOf(state).selected)
    }

    @Test
    fun `select all in single keeps first universe member`() {
        val prior = activeOf(items = listOf("b", "a", "c"))
        val state = reduce(prior, AnnotationSelectionEvent.SelectAll)
        assertEquals(setOf("a"), activeOf(state).selected)
    }

    @Test
    fun `select all beyond limit rejected as over limit`() {
        val items = (1..AnnotationSelectionLimits.MAX_SELECTION_SIZE + 1).map { "item-$it" }
        val prior = activeOf(mode = AnnotationSelectionMode.MULTI, items = items)
        val state = reduce(prior, AnnotationSelectionEvent.SelectAll)
        assertEquals(AnnotationSelectionRejectReason.OVER_LIMIT, rejectedReason(state))
    }

    @Test
    fun `invert on empty universe rejected as empty universe`() {
        val state = reduce(AnnotationSelectionResolver.initial(), AnnotationSelectionEvent.Invert)
        assertEquals(AnnotationSelectionRejectReason.EMPTY_UNIVERSE, rejectedReason(state))
    }

    @Test
    fun `invert in multi flips selection set`() {
        val prior = activeOf(
            mode = AnnotationSelectionMode.MULTI,
            items = listOf("a", "b", "c"),
            selected = setOf("a"),
        )
        val state = reduce(prior, AnnotationSelectionEvent.Invert)
        assertEquals(setOf("b", "c"), activeOf(state).selected)
    }

    @Test
    fun `invert in single keeps first complement member`() {
        val prior = activeOf(items = listOf("a", "b", "c"), selected = setOf("a"))
        val state = reduce(prior, AnnotationSelectionEvent.Invert)
        assertEquals(setOf("b"), activeOf(state).selected)
    }

    // —— 删除移出 ——

    @Test
    fun `remove deleted prunes universe and selection and stays active empty`() {
        val prior = activeOf(
            mode = AnnotationSelectionMode.MULTI,
            items = listOf("a", "b", "c"),
            selected = setOf("a", "b"),
        )
        val afterFirst = reduce(prior, AnnotationSelectionEvent.RemoveDeleted(listOf("a", "c")))
        val first = activeOf(afterFirst)
        assertEquals(listOf("b"), first.items)
        assertEquals(setOf("b"), first.selected)
        val afterSecond = reduce(afterFirst, AnnotationSelectionEvent.RemoveDeleted(listOf("b")))
        val second = activeOf(afterSecond)
        assertTrue(second.items.isEmpty())
        assertTrue(second.selected.isEmpty())
    }

    @Test
    fun `remove deleted unknown ids treated as set difference`() {
        val prior = activeOf(items = listOf("a", "b"), selected = setOf("a"))
        val state = reduce(prior, AnnotationSelectionEvent.RemoveDeleted(listOf("zzz")))
        assertEquals(prior, state)
    }

    // —— 拒绝态吸收与序列归约 ——

    @Test
    fun `rejected state absorbs further events`() {
        val rejected = reduce(AnnotationSelectionResolver.initial(), AnnotationSelectionEvent.Select("z"))
        val state = reduce(rejected, AnnotationSelectionEvent.SelectAll)
        assertEquals(rejected, state)
    }

    @Test
    fun `reduce all applies sequence in order`() {
        val events = listOf(
            AnnotationSelectionEvent.LoadItems(listOf("a", "b", "c")),
            AnnotationSelectionEvent.Select("a"),
            AnnotationSelectionEvent.EnterMode("multi"),
            AnnotationSelectionEvent.Select("b"),
        )
        val state = AnnotationSelectionResolver.reduceAll(AnnotationSelectionResolver.initial(), events)
        val active = activeOf(state)
        assertEquals(AnnotationSelectionMode.MULTI, active.mode)
        assertEquals(setOf("a", "b"), active.selected)
    }

    @Test
    fun `reduce all empty sequence returns initial`() {
        val state = AnnotationSelectionResolver.reduceAll(
            AnnotationSelectionResolver.initial(),
            emptyList(),
        )
        assertEquals(AnnotationSelectionResolver.initial(), state)
    }

    // —— 识别码别名与确定序 ——

    @Test
    fun `mode from code recognizes aliases and rejects garbage`() {
        assertEquals(AnnotationSelectionMode.SINGLE, AnnotationSelectionMode.fromCode("single"))
        assertEquals(AnnotationSelectionMode.SINGLE, AnnotationSelectionMode.fromCode("单选"))
        assertEquals(AnnotationSelectionMode.MULTI, AnnotationSelectionMode.fromCode("multi"))
        assertEquals(AnnotationSelectionMode.MULTI, AnnotationSelectionMode.fromCode("多选"))
        assertTrue(AnnotationSelectionMode.fromCode("") == null)
        assertTrue(AnnotationSelectionMode.fromCode("grid") == null)
        assertTrue(AnnotationSelectionMode.fromCode(null) == null)
    }

    @Test
    fun `selected ids are sorted deterministically`() {
        val active = activeOf(
            mode = AnnotationSelectionMode.MULTI,
            items = listOf("a", "b", "c"),
            selected = setOf("c", "a", "b"),
        )
        assertEquals(listOf("a", "b", "c"), active.selectedIds)
        assertEquals(3, active.selectedCount)
    }

    @Test
    fun `default selection limit constant is positive`() {
        assertTrue(AnnotationSelectionLimits.MAX_SELECTION_SIZE > 0)
    }
}
