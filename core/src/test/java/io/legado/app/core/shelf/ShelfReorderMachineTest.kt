package io.legado.app.core.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分组拖拽重排裁决器单测：锁定组内上移 / 下移 / 首尾、原位、两侧越界钳制、跨组鉴权、
 * 不存在 / 重复 id 拒收、空书目、单条、幂等、相对序不变、大列表抽样与多组共存。
 * 纯 JVM，无 android / ui 依赖。
 */
class ShelfReorderMachineTest {

    /** 构造定位快照：组内下标按列表次序回填。 */
    private fun item(id: String, group: String, index: Int) =
        ShelfReorderItem(id = id, groupKey = group, groupIndex = index)

    /** 按「组键 -> id 序列」构造书目 Map；下标随次序生成。 */
    private fun groupsOf(vararg pairs: Pair<String, List<String>>): Map<String, List<ShelfReorderItem>> =
        pairs.associate { (group, ids) ->
            group to ids.mapIndexed { index, id -> item(id, group, index) }
        }

    private fun ids(state: ShelfReorderState): List<String> = when (state) {
        is ShelfReorderState.Reordered -> state.sequence.map { it.id }
        is ShelfReorderState.Clamped -> state.sequence.map { it.id }
        is ShelfReorderState.KeptInPlace -> emptyList()
        is ShelfReorderState.Rejected -> emptyList()
    }

    @Test
    fun `move item upward within group returns new sequence`() {
        // 断言①：b 从下标 1 上移到 0，其余条目相对序不变。
        val groups = groupsOf("G" to listOf("a", "b", "c", "d"))
        val state = ShelfReorderMachine.reorder(groups, event("b", null, 0))
        assertEquals(listOf("b", "a", "c", "d"), ids(state))
    }

    @Test
    fun `move item downward within group returns new sequence`() {
        // 断言②：a 从下标 0 下移到 2。
        val groups = groupsOf("G" to listOf("a", "b", "c", "d"))
        val state = ShelfReorderMachine.reorder(groups, event("a", null, 2))
        assertEquals(listOf("b", "c", "a", "d"), ids(state))
    }

    @Test
    fun `move item to first position`() {
        // 断言③：c 移到组首。
        val groups = groupsOf("G" to listOf("a", "b", "c", "d"))
        val state = ShelfReorderMachine.reorder(groups, event("c", null, 0))
        assertEquals(listOf("c", "a", "b", "d"), ids(state))
    }

    @Test
    fun `move item to last position`() {
        // 断言④：a 移到组尾。
        val groups = groupsOf("G" to listOf("a", "b", "c", "d"))
        val state = ShelfReorderMachine.reorder(groups, event("a", null, 3))
        assertEquals(listOf("b", "c", "d", "a"), ids(state))
    }

    @Test
    fun `drag to own index returns kept in place`() {
        // 断言⑤：目标下标即当前下标，返回原位态并携带原下标，序列不变。
        val groups = groupsOf("G" to listOf("a", "b", "c"))
        val state = ShelfReorderMachine.reorder(groups, event("b", null, 1))
        assertTrue(state is ShelfReorderState.KeptInPlace)
        assertEquals(1, (state as ShelfReorderState.KeptInPlace).index)
    }

    @Test
    fun `negative target index clamps to zero and reports both indices`() {
        // 断言⑥：上侧越界（负数）钳制到 0，钳制态同时回报请求下标与钳制后下标。
        val groups = groupsOf("G" to listOf("a", "b", "c", "d"))
        val state = ShelfReorderMachine.reorder(groups, event("b", null, -2))
        assertTrue(state is ShelfReorderState.Clamped)
        val clamped = state as ShelfReorderState.Clamped
        assertEquals(-2, clamped.requestedIndex)
        assertEquals(0, clamped.clampedIndex)
        assertEquals(listOf("b", "a", "c", "d"), clamped.sequence.map { it.id })
    }

    @Test
    fun `overlarge target index clamps to last and reports both indices`() {
        // 断言⑦：下侧越界（超过 size-1）钳制到末位，不静默交换。
        val groups = groupsOf("G" to listOf("a", "b", "c", "d"))
        val state = ShelfReorderMachine.reorder(groups, event("a", null, 9))
        assertTrue(state is ShelfReorderState.Clamped)
        val clamped = state as ShelfReorderState.Clamped
        assertEquals(9, clamped.requestedIndex)
        assertEquals(3, clamped.clampedIndex)
        assertEquals(listOf("b", "c", "d", "a"), clamped.sequence.map { it.id })
    }

    @Test
    fun `cross group move without authorization is rejected`() {
        // 断言⑧：原组与目标组不一致且未授权，落跨组未授权拒收。
        val groups = groupsOf("G1" to listOf("a", "b"), "G2" to listOf("c"))
        val state = ShelfReorderMachine.reorder(groups, event("a", "G2", 0), allowCrossGroup = false)
        assertTrue(state is ShelfReorderState.Rejected)
        assertEquals(
            ShelfReorderRejectReason.CROSS_GROUP_UNAUTHORIZED,
            (state as ShelfReorderState.Rejected).reason,
        )
    }

    @Test
    fun `cross group move with explicit target key and authorization passes`() {
        // 断言⑨：显式带目标组键且授权，条目移入目标组指定下标，组键与下标回填。
        val groups = groupsOf("G1" to listOf("a", "b"), "G2" to listOf("c"))
        val state = ShelfReorderMachine.moveAcrossGroup(groups, "a", "G2", 0)
        assertTrue(state is ShelfReorderState.Reordered)
        val sequence = (state as ShelfReorderState.Reordered).sequence
        assertEquals(listOf("a", "c"), sequence.map { it.id })
        assertEquals("G2", sequence.first { it.id == "a" }.groupKey)
        assertEquals(0, sequence.first { it.id == "a" }.groupIndex)
    }

    @Test
    fun `unknown item is rejected`() {
        // 断言⑩：拖拽条目不在书目内，显式拒收，不新建占位条目。
        val groups = groupsOf("G" to listOf("a", "b"))
        val state = ShelfReorderMachine.reorder(groups, event("z", null, 0))
        assertTrue(state is ShelfReorderState.Rejected)
        assertEquals(
            ShelfReorderRejectReason.UNKNOWN_ITEM,
            (state as ShelfReorderState.Rejected).reason,
        )
    }

    @Test
    fun `duplicate id is rejected`() {
        // 断言⑪：同一 id 出现在两组（或组内重号），整批拒收待上层归一。
        val groups = groupsOf("G1" to listOf("a", "b"), "G2" to listOf("a", "c"))
        val state = ShelfReorderMachine.reorder(groups, event("a", null, 0))
        assertTrue(state is ShelfReorderState.Rejected)
        assertEquals(
            ShelfReorderRejectReason.DUPLICATE_ID,
            (state as ShelfReorderState.Rejected).reason,
        )
    }

    @Test
    fun `empty book list rejects unknown item`() {
        // 断言⑫：空书目上任何拖拽都落条目不存在，不出空态壳。
        val state = ShelfReorderMachine.reorder(emptyMap(), event("a", null, 0))
        assertTrue(state is ShelfReorderState.Rejected)
        assertEquals(
            ShelfReorderRejectReason.UNKNOWN_ITEM,
            (state as ShelfReorderState.Rejected).reason,
        )
    }

    @Test
    fun `single item group keeps place and clamps out of bounds`() {
        // 断言⑬：单条组内拖到自身下标为原位；越界钳制到唯一下标 0。
        val groups = groupsOf("G" to listOf("x"))
        val inPlace = ShelfReorderMachine.reorder(groups, event("x", null, 0))
        assertTrue(inPlace is ShelfReorderState.KeptInPlace)
        val clamped = ShelfReorderMachine.reorder(groups, event("x", null, 7))
        assertTrue(clamped is ShelfReorderState.Clamped)
        assertEquals(0, (clamped as ShelfReorderState.Clamped).clampedIndex)
        assertEquals(listOf("x"), clamped.sequence.map { it.id })
    }

    @Test
    fun `same input twice yields identical result (idempotent)`() {
        // 断言⑭：同一输入裁决两次，结果序列逐位一致，不依赖调用次序。
        val groups = groupsOf("G" to listOf("a", "b", "c", "d", "e"))
        val first = ShelfReorderMachine.reorder(groups, event("d", null, 1))
        val second = ShelfReorderMachine.reorder(groups, event("d", null, 1))
        assertEquals(ids(first), ids(second))
    }

    @Test
    fun `other items keep relative order after reorder`() {
        // 断言⑮：被移动条目之外，其余条目相对输入次序保持不变。
        val groups = groupsOf("G" to listOf("a", "b", "c", "d", "e"))
        val state = ShelfReorderMachine.reorder(groups, event("d", null, 1))
        assertEquals(listOf("a", "d", "b", "c", "e"), ids(state))
    }

    @Test
    fun `large list sample moves item and preserves the rest`() {
        // 断言⑯：50 条大列表抽样，37 号移到 12 号位；条数不减、其余条目相对序不变。
        val ids = (0 until 50).map { "i$it" }
        val groups = groupsOf("G" to ids)
        val state = ShelfReorderMachine.reorder(groups, event("i37", null, 12))
        val sequence = ids(state)
        assertEquals(50, sequence.size)
        assertEquals("i37", sequence[12])
        val rest = sequence.filterNot { it == "i37" }
        assertEquals(ids.filterNot { it == "i37" }, rest)
    }

    @Test
    fun `multiple groups coexist and reorder stays inside target group`() {
        // 断言⑰：两组共存时，G2 组内重排只产出 G2 新序列；G1 条目不被卷入。
        val groups = groupsOf("G1" to listOf("a", "b"), "G2" to listOf("c", "d", "e"))
        val state = ShelfReorderMachine.reorder(groups, event("d", "G2", 0))
        assertEquals(listOf("d", "c", "e"), ids(state))
    }

    @Test
    fun `cross group move missing target key is rejected`() {
        // 断言⑱：跨组移动未显式带目标组键（null 或空白），落缺目标组键拒收，不猜组。
        val groups = groupsOf("G1" to listOf("a", "b"), "G2" to listOf("c"))
        val nullKey = ShelfReorderMachine.moveAcrossGroup(groups, "a", null, 0)
        val blankKey = ShelfReorderMachine.moveAcrossGroup(groups, "a", "  ", 0)
        assertTrue(nullKey is ShelfReorderState.Rejected)
        assertEquals(
            ShelfReorderRejectReason.MISSING_TARGET_GROUP_KEY,
            (nullKey as ShelfReorderState.Rejected).reason,
        )
        assertTrue(blankKey is ShelfReorderState.Rejected)
        assertEquals(
            ShelfReorderRejectReason.MISSING_TARGET_GROUP_KEY,
            (blankKey as ShelfReorderState.Rejected).reason,
        )
    }

    @Test
    fun `authorized cross group into absent target group is rejected`() {
        // 断言⑲：已授权但目标分组不存在，仍显式拒收，不新建空组壳。
        val groups = groupsOf("G1" to listOf("a", "b"), "G2" to listOf("c"))
        val state = ShelfReorderMachine.reorder(
            groups,
            event("a", "Ghost", 0),
            allowCrossGroup = true,
        )
        assertTrue(state is ShelfReorderState.Rejected)
        assertEquals(
            ShelfReorderRejectReason.CROSS_GROUP_UNAUTHORIZED,
            (state as ShelfReorderState.Rejected).reason,
        )
    }

    @Test
    fun `cross group clamp reports requested and clamped index`() {
        // 断言⑳：跨组落入超界下标，钳制到目标组末位并回报两侧下标。
        val groups = groupsOf("G1" to listOf("a"), "G2" to listOf("c", "d"))
        val state = ShelfReorderMachine.moveAcrossGroup(groups, "a", "G2", 9)
        assertTrue(state is ShelfReorderState.Clamped)
        val clamped = state as ShelfReorderState.Clamped
        assertEquals(9, clamped.requestedIndex)
        assertEquals(1, clamped.clampedIndex)
        assertEquals(listOf("c", "a", "d"), clamped.sequence.map { it.id })
    }

    @Test
    fun `reordered sequence carries recomputed group indices`() {
        // 断言㉑：新序列内组内下标按新位次 0..n-1 重算，不残留旧下标。
        val groups = groupsOf("G" to listOf("a", "b", "c", "d"))
        val state = ShelfReorderMachine.reorder(groups, event("a", null, 3))
        val sequence = (state as ShelfReorderState.Reordered).sequence
        assertEquals((0 until 4).toList(), sequence.map { it.groupIndex })
    }

    private fun event(
        itemId: String,
        targetGroupKey: String?,
        targetIndex: Int,
    ) = ShelfReorderEvent.DragItem(
        itemId = itemId,
        targetGroupKey = targetGroupKey,
        targetIndex = targetIndex,
    )
}
