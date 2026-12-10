package io.legado.app.core.host.shelfdrop

import io.legado.app.core.host.shelfdrop.DropEvent
import io.legado.app.core.host.shelfdrop.DropHostState
import io.legado.app.core.host.shelfdrop.DropItem
import io.legado.app.core.host.shelfdrop.DropMark
import io.legado.app.core.host.shelfdrop.DropState
import io.legado.app.core.host.shelfdrop.REASON_NO_ITEMS
import io.legado.app.core.host.shelfdrop.ShelfDropHost
import io.legado.app.core.host.shelfdrop.ShelfDropStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfdrop 下拉浮层状态机纯 JVM 单测。
 *
 * 判据回源派单 §4：打开 / 关闭保留勾选、多选上限拒绝不动集合、全选只收可选、
 * 禁用项不动作、零条目 Empty 原因码、Failed 与幂等。断言按集合 / 快照全等比对。
 */
class ShelfDropHostTest {

    private fun item(id: String, enabled: Boolean = true) = DropItem(id, "标签$id", enabled)

    private fun stateOf(result: DropResult): DropState = when (result.state) {
        is DropHostState.Ready -> result.state.state
        is DropHostState.Empty -> error("回执不应为 Empty：${result.state}")
        is DropHostState.Failed -> error("回执不应为 Failed：${result.state}")
    }

    // §4 判据 1 · Open 置展开并记录锚点纵坐标。
    @Test
    fun `open sets expanded anchor and items`() {
        val host = ShelfDropHost()
        val result = host.accept(DropEvent.Open(anchorY = 120, items = listOf(item("a"), item("b"))))
        val state = stateOf(result)
        assertTrue(state.expanded)
        assertEquals(120, state.anchorY)
        assertEquals(listOf("a", "b"), state.items.map { it.id })
    }

    // §4 判据 1 · Close 只清展开态，勾选保留。
    @Test
    fun `close keeps selection and collapses panel`() {
        val host = ShelfDropHost()
        host.accept(DropEvent.Open(0, listOf(item("a"), item("b"))))
        host.accept(DropEvent.ToggleItem("a"))
        val closed = host.accept(DropEvent.Close)
        val state = stateOf(closed)
        assertFalse(state.expanded)
        assertEquals(setOf("a"), state.selected)
    }

    // §4 判据 2 · ToggleItem 勾选再点取消，集合同步增减。
    @Test
    fun `toggle item adds and removes selection`() {
        val host = ShelfDropHost()
        host.accept(DropEvent.Open(0, listOf(item("a"), item("b"))))
        val added = host.accept(DropEvent.ToggleItem("a"))
        assertEquals(setOf("a"), stateOf(added).selected)
        val removed = host.accept(DropEvent.ToggleItem("a"))
        assertTrue(stateOf(removed).selected.isEmpty())
    }

    // §4 判据 4 · 命中禁用项：不动作，mark = INVALID，原集合不变。
    @Test
    fun `toggle disabled item is invalid and selection unchanged`() {
        val host = ShelfDropHost()
        host.accept(DropEvent.Open(0, listOf(item("a"), item("off", enabled = false))))
        host.accept(DropEvent.ToggleItem("a"))
        val result = host.accept(DropEvent.ToggleItem("off"))
        assertEquals(DropMark.INVALID, result.mark)
        assertTrue(result.reason != null)
        assertEquals(setOf("a"), stateOf(result).selected)
    }

    // §4 判据 3 · SelectAll 只选可选项，禁选项不进集合。
    @Test
    fun `select all picks enabled items only`() {
        val host = ShelfDropHost()
        host.accept(DropEvent.Open(0, listOf(item("a"), item("off", enabled = false), item("b"))))
        val result = host.accept(DropEvent.SelectAll)
        assertEquals(setOf("a", "b"), stateOf(result).selected)
    }

    // §4 判据 3 · Clear 清空勾选。
    @Test
    fun `clear empties selection`() {
        val host = ShelfDropHost()
        host.accept(DropEvent.Open(0, listOf(item("a"), item("b"))))
        host.accept(DropEvent.SelectAll)
        val result = host.accept(DropEvent.Clear)
        assertTrue(stateOf(result).selected.isEmpty())
    }

    // §4 判据 · SelectSingle 单选替换原集合。
    @Test
    fun `select single replaces previous selection`() {
        val host = ShelfDropHost()
        host.accept(DropEvent.Open(0, listOf(item("a"), item("b"), item("c"))))
        host.accept(DropEvent.SelectAll)
        val result = host.accept(DropEvent.SelectSingle("b"))
        assertEquals(setOf("b"), stateOf(result).selected)
    }

    // §4 判据 2 · 多选上限 8：第 9 次勾选被拒，selected 保持 8 条不回滚成空。
    @Test
    fun `ninth toggle is rejected and selection stays at eight`() {
        val items = (1..9).map { item("i$it") }
        val host = ShelfDropHost()
        host.accept(DropEvent.Open(0, items))
        for (n in 1..8) {
            val ok = host.accept(DropEvent.ToggleItem("i$n"))
            assertEquals(DropMark.OK, ok.mark)
        }
        val rejected = host.accept(DropEvent.ToggleItem("i9"))
        assertEquals(DropMark.REJECTED, rejected.mark)
        assertEquals(8, stateOf(rejected).selected.size)
        assertEquals((1..8).map { "i$it" }.toSet(), stateOf(rejected).selected)
    }

    // §4 判据 5 · 零条目 Open 直接进 Empty，expanded = false，原因码 NO_ITEMS。
    @Test
    fun `open with no items yields empty state with reason code`() {
        val host = ShelfDropHost()
        val result = host.accept(DropEvent.Open(anchorY = 40, items = emptyList()))
        assertTrue(result.state is DropHostState.Empty)
        assertEquals(REASON_NO_ITEMS, (result.state as DropHostState.Empty).reason)
        assertFalse(stateOfOrExpanded(result))
    }

    // §4 判据 5 · DataMissing 进 Failed 态并携带原因。
    @Test
    fun `data missing yields failed state with reason`() {
        val host = ShelfDropHost()
        val result = host.accept(DropEvent.DataMissing("浮层数据加载失败"))
        assertTrue(result.state is DropHostState.Failed)
        assertEquals("浮层数据加载失败", (result.state as DropHostState.Failed).reason)
    }

    // §4 判据 6 · 重复 Close 幂等：展开态保持 false，回执一致。
    @Test
    fun `repeated close is idempotent`() {
        val host = ShelfDropHost()
        host.accept(DropEvent.Open(0, listOf(item("a"))))
        host.accept(DropEvent.ToggleItem("a"))
        val c1 = host.accept(DropEvent.Close)
        val c2 = host.accept(DropEvent.Close)
        assertFalse(stateOf(c1).expanded)
        assertEquals(stateOf(c1).selected, stateOf(c2).selected)
        assertEquals(setOf("a"), stateOf(c2).selected)
    }

    // §4 判据 6 · Close 后再 Open：恢复上次勾选，锚点取新值。
    @Test
    fun `reopen restores selection and applies new anchor`() {
        val host = ShelfDropHost()
        host.accept(DropEvent.Open(100, listOf(item("a"), item("b"))))
        host.accept(DropEvent.ToggleItem("a"))
        host.accept(DropEvent.Close)
        val reopened = host.accept(DropEvent.Open(200, listOf(item("a"), item("b"))))
        val state = stateOf(reopened)
        assertTrue(state.expanded)
        assertEquals(200, state.anchorY)
        assertEquals(setOf("a"), state.selected)
    }

    // 边界：Open 换新条目集合后，旧集合里已不存在的勾选自动失效。
    @Test
    fun `stale selection drops on new item set`() {
        val host = ShelfDropHost()
        host.accept(DropEvent.Open(0, listOf(item("a"), item("b"))))
        host.accept(DropEvent.ToggleItem("a"))
        val reopened = host.accept(DropEvent.Open(0, listOf(item("b"), item("c"))))
        assertTrue(stateOf(reopened).selected.isEmpty())
    }

    // 对账：事件 / 被拒 / 非法计数如实累计；Empty 基线与实测快照不同对象。
    @Test
    fun `stats count events rejected and invalid`() {
        val host = ShelfDropHost()
        host.accept(DropEvent.Open(0, listOf(item("a"), item("off", enabled = false))))
        host.accept(DropEvent.ToggleItem("off"))
        host.accept(DropEvent.Close)
        val stats: ShelfDropStats = host.stats()
        assertTrue(stats.events >= 3)
        assertEquals(1L, stats.invalid)
        assertEquals(0L, stats.clamped)
        assertFalse(ShelfDropStats.Empty === stats)
        assertEquals(0, ShelfDropStats.Empty.snapshot()["rejected"])
    }

    private fun stateOfOrExpanded(result: DropResult): Boolean = when (result.state) {
        is DropHostState.Ready -> result.state.state.expanded
        is DropHostState.Empty -> false
        is DropHostState.Failed -> false
    }

    // 主路径：首条可选项勾选通过，标记 OK，不计 invalid。
    @Test
    fun `first enabled toggle passes ok`() {
        val host = ShelfDropHost()
        host.accept(DropEvent.Open(0, listOf(item("a"), item("b"))))
        val result = host.accept(DropEvent.ToggleItem("a"))
        assertEquals(DropMark.OK, result.mark)
        assertEquals(setOf("a"), stateOf(result).selected)
        assertEquals(0L, host.stats().invalid)
    }

    // 阈值等号边界：选满上限 8 条时第 8 次勾选仍通过，不拒、不回滚。
    @Test
    fun `selection reaches eight without rejection`() {
        val items = (1..8).map { item("i$it") }
        val host = ShelfDropHost()
        host.accept(DropEvent.Open(0, items))
        var last = host.accept(DropEvent.ToggleItem("i1"))
        for (n in 2..8) {
            last = host.accept(DropEvent.ToggleItem("i$n"))
        }
        assertEquals(DropMark.OK, last.mark)
        assertEquals(8, stateOf(last).selected.size)
        assertEquals(0L, host.stats().rejected)
    }
}
