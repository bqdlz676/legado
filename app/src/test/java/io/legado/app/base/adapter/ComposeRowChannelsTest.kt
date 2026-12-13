package io.legado.app.base.adapter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Compose 列表桥件四条可选通道的纯 JVM 单测。
 *
 * 覆盖口径（不触 Android View / RecyclerView / Compose 组合）：
 * - 拖拽交换顺序回调：[DragPlan.adjacentSwaps] 生成的相邻交换序列，向下 / 向上 / 原位三态；
 * - 多选集合增减：toggle 增减、全选、清空、反选；
 * - 单选互斥切换：后选覆盖先选，清除后回到 null；
 * - header / item 混排顺序：[RowEntry] 分类序列与原条目顺序一致。
 */
class ComposeRowChannelsTest {

    // ===== 拖拽重排通道 =====

    @Test
    fun `drag plan swaps downward from smaller index to larger`() {
        val swaps = DragPlan.adjacentSwaps(from = 1, to = 4)
        assertEquals(listOf(1 to 2, 2 to 3, 3 to 4), swaps)

        val list = mutableListOf("a", "b", "c", "d", "e")
        applySwaps(list, swaps)
        // 原下标 1 的 b 被逐对交换推到下标 4。
        assertEquals(listOf("a", "c", "d", "b", "e"), list)
    }

    @Test
    fun `drag plan swaps upward from larger index to smaller`() {
        val swaps = DragPlan.adjacentSwaps(from = 4, to = 1)
        assertEquals(listOf(4 to 3, 3 to 2, 2 to 1), swaps)

        val list = mutableListOf("a", "b", "c", "d", "e")
        applySwaps(list, swaps)
        // 原下标 4 的 e 被逐对交换推到下标 1。
        assertEquals(listOf("a", "e", "b", "c", "d"), list)
    }

    @Test
    fun `drag plan equal position yields empty swap sequence`() {
        assertTrue(DragPlan.adjacentSwaps(from = 2, to = 2).isEmpty())
    }

    // ===== 滑动多选通道 =====

    @Test
    fun `selection toggle adds item then removes it`() {
        val state = SelectionState<String>()
        assertFalse(state.isSelected("a"))

        assertTrue(state.toggle("a"))
        assertTrue(state.isSelected("a"))
        assertEquals(setOf("a"), state.selected)
        assertEquals(1, state.size)

        assertFalse(state.toggle("a"))
        assertFalse(state.isSelected("a"))
        assertTrue(state.isEmpty())
    }

    @Test
    fun `selection selectAll clear and invert flip membership`() {
        val items = listOf("a", "b", "c")
        val state = SelectionState<String>()

        state.selectAll(items)
        assertEquals(setOf("a", "b", "c"), state.selected)

        state.clear()
        assertTrue(state.isEmpty())

        // 先选中 a、b，反选后 a、b 移出，c 加入。
        state.select("a")
        state.select("b")
        state.invert(items)
        assertEquals(setOf("c"), state.selected)

        // 再次反选回到 a、b。
        state.invert(items)
        assertEquals(setOf("a", "b"), state.selected)
    }

    // ===== 单选组通道 =====

    @Test
    fun `single select keeps only latest choice and clears to null`() {
        val state = SingleSelectState<String>()
        assertNull(state.selected)

        state.select("a")
        assertTrue(state.isSelected("a"))
        assertFalse(state.isSelected("b"))

        state.select("b")
        // 互斥：后选覆盖先选，a 不再选中。
        assertFalse(state.isSelected("a"))
        assertTrue(state.isSelected("b"))
        assertEquals("b", state.selected)

        state.clear()
        assertNull(state.selected)
    }

    // ===== header / item 混排通道 =====

    @Test
    fun `row entries preserve mixed header item order`() {
        val entries = listOf(
            RowEntry(RowKind.HEADER, "目录规则"),
            RowEntry(RowKind.ITEM, "规则甲"),
            RowEntry(RowKind.ITEM, "规则乙"),
            RowEntry(RowKind.HEADER, "高亮规则"),
            RowEntry(RowKind.ITEM, "规则丙"),
        )

        assertEquals(
            listOf(RowKind.HEADER, RowKind.ITEM, RowKind.ITEM, RowKind.HEADER, RowKind.ITEM),
            entries.map { it.kind },
        )
        assertEquals(listOf("目录规则", "规则甲", "规则乙", "高亮规则", "规则丙"), entries.map { it.item })
    }

    private fun applySwaps(list: MutableList<String>, swaps: List<Pair<Int, Int>>) {
        swaps.forEach { (from, to) ->
            val tmp = list[from]
            list[from] = list[to]
            list[to] = tmp
        }
    }
}
