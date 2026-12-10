package io.legado.app.core.host.shelfgroup

import io.legado.app.core.host.shelfgroup.GroupEvent
import io.legado.app.core.host.shelfgroup.GroupHostState
import io.legado.app.core.host.shelfgroup.GroupKind
import io.legado.app.core.host.shelfgroup.GroupMark
import io.legado.app.core.host.shelfgroup.GroupSnapshot
import io.legado.app.core.host.shelfgroup.ShelfBook
import io.legado.app.core.host.shelfgroup.ShelfGroup
import io.legado.app.core.host.shelfgroup.ShelfGroupHost
import io.legado.app.core.host.shelfgroup.ShelfGroupStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfgroup 分组状态机纯 JVM 单测。
 *
 * 判据回源派单 §2：四键位重算、缺失落兜底不丢书、空组隐藏 / 折叠集合、
 * 移动越界驳回与双列表更新、四态显式、复位与幂等。断言按列表 / 集合全等比对，
 * 改坏即红，不做子串放宽。
 */
class ShelfGroupHostTest {

    private fun book(
        id: String,
        category: String? = null,
        author: String? = null,
        groupId: String? = null,
    ) = ShelfBook(id, "书名$id", category, author, groupId)

    private fun snapshotOf(result: GroupResult): GroupSnapshot = when (result.state) {
        is GroupHostState.Ready -> result.state.snapshot
        is GroupHostState.Degraded -> result.state.snapshot
        is GroupHostState.Empty -> result.state.snapshot
        is GroupHostState.Failed -> error("回执不应为 Failed：${result.state}")
    }

    private fun readyHost(books: List<ShelfBook>, groups: List<ShelfGroup> = emptyList()): ShelfGroupHost {
        val host = ShelfGroupHost()
        host.accept(GroupEvent.DataReady(books, groups))
        return host
    }

    // §2 判据 1 · 分类分组：组序按组名字典序。
    @Test
    fun `category grouping orders groups by title lexicographically`() {
        val books = listOf(
            book("b1", category = "武侠"),
            book("b2", category = "科幻"),
            book("b3", category = "历史"),
            book("b4", category = "科幻"),
        )
        val result = readyHost(books).accept(GroupEvent.SwitchKind(GroupKind.CATEGORY))
        val snapshot = snapshotOf(result)
        // 码点序：历 U+5386 < 武 U+6B66 < 科 U+79D1
        assertEquals(listOf("历史", "武侠", "科幻"), snapshot.groups.map { it.title })
        assertEquals(listOf("b3"), snapshot.booksByGroup["历史"])
        assertEquals(listOf("b1"), snapshot.booksByGroup["武侠"])
        assertEquals(listOf("b2", "b4"), snapshot.booksByGroup["科幻"])
    }

    // §2 判据 1 · 作者分组：按作者名分桶。
    @Test
    fun `author grouping buckets by author name`() {
        val books = listOf(
            book("b1", author = "鲁迅"),
            book("b2", author = "老舍"),
            book("b3", author = "鲁迅"),
        )
        val result = readyHost(books).accept(GroupEvent.SwitchKind(GroupKind.AUTHOR))
        val snapshot = snapshotOf(result)
        assertEquals(setOf("鲁迅", "老舍"), snapshot.groups.map { it.title }.toSet())
        assertEquals(listOf("b1", "b3"), snapshot.booksByGroup["鲁迅"])
    }

    // §2 判据 1 · 阅读状态键位：当前模型无进度字段，全部并入「未标注」单桶。
    @Test
    fun `read state grouping falls into single labeled bucket`() {
        val books = listOf(book("b1", category = "武侠"), book("b2", category = "科幻"))
        val result = readyHost(books).accept(GroupEvent.SwitchKind(GroupKind.READ_STATE))
        val snapshot = snapshotOf(result)
        assertEquals(1, snapshot.groups.size)
        assertEquals("未标注", snapshot.groups.first().title)
        assertEquals(listOf("b1", "b2"), snapshot.booksByGroup[snapshot.groups.first().id])
    }

    // §2 判据 1 · 自定义分组：组序按输入序，不做字典序重排。
    @Test
    fun `custom grouping keeps supplied input order`() {
        val groups = listOf(
            ShelfGroup("g-b", "乙组", GroupKind.CUSTOM),
            ShelfGroup("g-a", "甲组", GroupKind.CUSTOM),
        )
        val books = listOf(
            book("b1", groupId = "g-b"),
            book("b2", groupId = "g-a"),
        )
        val result = readyHost(books, groups).accept(GroupEvent.SwitchKind(GroupKind.CUSTOM))
        val snapshot = snapshotOf(result)
        assertEquals(listOf("g-b", "g-a"), snapshot.groups.map { it.id })
        assertEquals(listOf("b1"), snapshot.booksByGroup["g-b"])
        assertEquals(listOf("b2"), snapshot.booksByGroup["g-a"])
    }

    // §2 判据 2 · category 为 null：落「未分类」，一本不丢、不抛异常。
    @Test
    fun `null category books fall into uncategorized without loss`() {
        val books = listOf(
            book("b1", category = "武侠"),
            book("b2"),
            book("b3"),
        )
        val result = readyHost(books).accept(GroupEvent.SwitchKind(GroupKind.CATEGORY))
        val snapshot = snapshotOf(result)
        val fallback = snapshot.groups.first { it.title == "未分类" }
        assertEquals(listOf("b2", "b3"), snapshot.booksByGroup[fallback.id])
        assertEquals(3, snapshot.groups.sumOf { snapshot.booksByGroup[it.id].orEmpty().size })
    }

    // §2 判据 2 · author 为 null：落「佚名」兜底组。
    @Test
    fun `null author books fall into anonymous bucket`() {
        val books = listOf(book("b1", author = "鲁迅"), book("b2"), book("b3"))
        val result = readyHost(books).accept(GroupEvent.SwitchKind(GroupKind.AUTHOR))
        val snapshot = snapshotOf(result)
        val anonymous = snapshot.groups.first { it.title == "佚名" }
        assertEquals(listOf("b2", "b3"), snapshot.booksByGroup[anonymous.id])
    }

    // §2 判据 3 · 空组默认隐藏：无书的分类不出现在快照里。
    @Test
    fun `empty groups are hidden from snapshot`() {
        val books = listOf(book("b1", category = "武侠"))
        val result = readyHost(books).accept(GroupEvent.SwitchKind(GroupKind.CATEGORY))
        val snapshot = snapshotOf(result)
        assertEquals(listOf("武侠"), snapshot.groups.map { it.title })
        assertFalse(snapshot.groups.any { it.title == "科幻" })
    }

    // §2 判据 3 · collapsed 只存显式折叠的 id；展开后移出集合。
    @Test
    fun `collapsed stores explicit ids only and expand removes them`() {
        val books = listOf(book("b1", category = "武侠"), book("b2", category = "科幻"))
        val host = readyHost(books)
        val first = host.accept(GroupEvent.Collapse("武侠"))
        assertEquals(setOf("武侠"), snapshotOf(first).collapsed)
        val again = host.accept(GroupEvent.Collapse("武侠"))
        assertEquals(setOf("武侠"), snapshotOf(again).collapsed)
        val expanded = host.accept(GroupEvent.Expand("武侠"))
        assertTrue(snapshotOf(expanded).collapsed.isEmpty())
    }

    // §2 判据 4 · 移入不存在的组：不动作，mark = INVALID，快照不变。
    @Test
    fun `move book to unknown group is invalid and state unchanged`() {
        val books = listOf(book("b1", groupId = "g1"), book("b2", groupId = "g1"))
        val groups = listOf(ShelfGroup("g1", "一组", GroupKind.CUSTOM))
        val host = readyHost(books, groups)
        val before = snapshotOf(host.accept(GroupEvent.SwitchKind(GroupKind.CUSTOM)))
        val result = host.accept(GroupEvent.MoveBook("b1", "nope"))
        assertEquals(GroupMark.INVALID, result.mark)
        assertTrue(result.reason != null)
        val after = snapshotOf(result)
        assertEquals(before.booksByGroup, after.booksByGroup)
        assertEquals(listOf("b1", "b2"), after.booksByGroup["g1"])
    }

    // §2 判据 4 · 移入自定义组成功：原组移除、新组加入，两个列表都更新。
    @Test
    fun `move book to custom group updates both old and new lists`() {
        val groups = listOf(
            ShelfGroup("g1", "一组", GroupKind.CUSTOM),
            ShelfGroup("g2", "二组", GroupKind.CUSTOM),
        )
        val books = listOf(book("b1", groupId = "g1"), book("b2", groupId = "g2"))
        val host = readyHost(books, groups)
        host.accept(GroupEvent.SwitchKind(GroupKind.CUSTOM))
        val result = host.accept(GroupEvent.MoveBook("b1", "g2"))
        assertEquals(GroupMark.OK, result.mark)
        val snapshot = snapshotOf(result)
        assertFalse(snapshot.groups.any { it.id == "g1" })
        // 成员按原始书籍遍历顺序累加，overrides 只改组键、不把移入围的书追加到尾（主件 ShelfGroupHost.kt buildSnapshot），g2=[b1,b2]。
        assertEquals(listOf("b1", "b2"), snapshot.booksByGroup["g2"])
    }

    // §2 判据 5 · 零书：进入 Empty 态，快照为空集合而非 null。
    @Test
    fun `empty book list yields empty state with non null snapshot`() {
        val result = readyHost(emptyList()).accept(GroupEvent.SwitchKind(GroupKind.CATEGORY))
        assertTrue(result.state is GroupHostState.Empty)
        assertTrue(snapshotOf(result).groups.isEmpty())
        assertTrue(snapshotOf(result).booksByGroup.isEmpty())
    }

    // §2 判据 5 · DataMissing：进入 Failed 态并携带原因。
    @Test
    fun `data missing yields failed state with reason`() {
        val host = ShelfGroupHost()
        val result = host.accept(GroupEvent.DataMissing("书架离线，缓存为空"))
        assertTrue(result.state is GroupHostState.Failed)
        assertEquals("书架离线，缓存为空", (result.state as GroupHostState.Failed).reason)
    }

    // §2 判据 5 · 有书落兜底组进入 Degraded；字段齐备进入 Ready。
    @Test
    fun `degraded when fallback used and ready when complete`() {
        val degradedHost = readyHost(listOf(book("b1"), book("b2", category = "武侠")))
        assertTrue(degradedHost.accept(GroupEvent.SwitchKind(GroupKind.CATEGORY)).state is GroupHostState.Degraded)
        val readyHost = readyHost(listOf(book("b1", category = "武侠"), book("b2", category = "科幻")))
        assertTrue(readyHost.accept(GroupEvent.SwitchKind(GroupKind.CATEGORY)).state is GroupHostState.Ready)
    }

    // §2 判据 6 · Reset：回到分类分组、无折叠；已加载书籍保留。
    @Test
    fun `reset restores category kind and clears collapse`() {
        val books = listOf(book("b1", category = "武侠"), book("b2", author = "鲁迅"))
        val host = readyHost(books)
        host.accept(GroupEvent.SwitchKind(GroupKind.AUTHOR))
        host.accept(GroupEvent.Collapse("鲁迅"))
        val result = host.accept(GroupEvent.Reset)
        val snapshot = snapshotOf(result)
        assertEquals(GroupKind.CATEGORY, snapshot.groups.first().kind)
        assertTrue(snapshot.collapsed.isEmpty())
        assertEquals(listOf("b1"), snapshot.booksByGroup["武侠"])
    }

    // §2 判据 6 · 同一事件重复投递幂等：回执状态一致，折叠集合不膨胀。
    @Test
    fun `repeated events are idempotent`() {
        val books = listOf(book("b1", category = "武侠"))
        val host = readyHost(books)
        val r1 = host.accept(GroupEvent.Collapse("武侠"))
        val r2 = host.accept(GroupEvent.Collapse("武侠"))
        assertEquals(snapshotOf(r1).collapsed, snapshotOf(r2).collapsed)
        assertEquals(1, snapshotOf(r2).collapsed.size)
    }

    // 对账：事件总数与非法计数如实累计；Empty 基线与实测快照不同对象。
    @Test
    fun `stats count events and invalid entries`() {
        val host = readyHost(listOf(book("b1", category = "武侠")))
        host.accept(GroupEvent.MoveBook("b1", "ghost-group"))
        host.accept(GroupEvent.MoveBook("nobody", "ghost-group"))
        val stats: ShelfGroupStats = host.stats()
        assertTrue(stats.events >= 3)
        assertEquals(2L, stats.invalid)
        assertEquals(2L, stats.rejected)
        assertEquals(0L, stats.clamped)
        assertFalse(ShelfGroupStats.Empty === stats)
        assertEquals(0, ShelfGroupStats.Empty.snapshot()["invalid"])
    }

    // 主路径：单本分类齐备即落 Ready，回执 OK，不进兜底降级。
    @Test
    fun `single complete book lands ready with ok mark`() {
        val host = readyHost(listOf(book("b1", category = "武侠")))
        val result = host.accept(GroupEvent.SwitchKind(GroupKind.CATEGORY))
        assertEquals(GroupMark.OK, result.mark)
        assertTrue(result.state is GroupHostState.Ready)
        val snapshot = snapshotOf(result)
        assertEquals(listOf("b1"), snapshot.booksByGroup["武侠"])
    }

    // 边界：折叠不存在的组为 INVALID，折叠集合保持原样不动作。
    @Test
    fun `collapse unknown group is invalid and collapse set unchanged`() {
        val host = readyHost(listOf(book("b1", category = "武侠")))
        val before = snapshotOf(host.accept(GroupEvent.SwitchKind(GroupKind.CATEGORY))).collapsed
        val result = host.accept(GroupEvent.Collapse("ghost-group"))
        assertEquals(GroupMark.INVALID, result.mark)
        assertTrue(result.reason != null)
        assertEquals(before, snapshotOf(result).collapsed)
    }
}
