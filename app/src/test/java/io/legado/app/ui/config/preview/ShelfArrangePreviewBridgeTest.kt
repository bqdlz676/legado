package io.legado.app.ui.config.preview

import io.legado.app.core.host.shelfgroup.GroupKind
import io.legado.app.core.host.shelfgroup.ShelfBook
import io.legado.app.core.host.shelfsort.SortHostState
import io.legado.app.core.host.shelfsort.SortKey
import io.legado.app.core.host.shelfsort.SortableBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架排序 / 分组查看器桥单测：经 [ShelfArrangePreviewBridge] 对 core `shelfsort` / `shelfgroup`
 * Host 做断言。断言对象为排序序列、分组行、缺失 / 兜底计数、四态与统计计数；改坏行为即变红，
 * 不做子串放宽。
 */
class ShelfArrangePreviewBridgeTest {

    private fun bridge() = ShelfArrangePreviewBridge()

    private fun sortable(
        id: String,
        name: String,
        lastReadAt: Long? = 1_000L,
        progress: Float? = 0.3f,
        size: Long? = 100L,
    ) = SortableBook(id, name, lastReadAt, progress, size)

    private fun groupBook(id: String, name: String, category: String?, author: String?) =
        ShelfBook(id, name, category, author, null)

    @Test
    fun `initial snapshot is empty with zero stats`() {
        val view = bridge().snapshot()
        assertNull(view.sortState)
        assertNull(view.groupState)
        assertTrue(view.orderedNames.isEmpty())
        assertTrue(view.groups.isEmpty())
        assertTrue(view.fallbackBookIds.isEmpty())
        assertEquals(0, view.sortStats.events)
        assertEquals(0, view.groupStats.events)
        assertTrue(view.sortAppNote.isNotEmpty())
        assertTrue(view.groupAppNote.isNotEmpty())
    }

    @Test
    fun `loaded ready books sort by name and group by category`() {
        val bridge = bridge()
        val view = bridge.load(
            books = listOf(
                sortable("b1", "alpha"),
                sortable("b2", "beta"),
                sortable("b3", "gamma"),
            ),
            groupBooks = listOf(
                groupBook("b1", "alpha", "小说", "甲"),
                groupBook("b2", "beta", "小说", "乙"),
                groupBook("b3", "gamma", "历史", "丙"),
            ),
        )

        assertTrue(view.sortState is SortHostState.Ready)
        assertEquals(listOf("alpha", "beta", "gamma"), view.orderedNames)
        val byTitle = view.groups.associate { it.title to it.bookNames }
        assertEquals(listOf("alpha", "beta"), byTitle["小说"])
        assertEquals(listOf("gamma"), byTitle["历史"])
        // 桥确实被调：两个 Host 都收到过事件。
        assertTrue(view.sortStats.events >= 1)
        assertTrue(view.groupStats.events >= 1)
    }

    @Test
    fun `missing name books fall to last and counted degraded`() {
        val bridge = bridge()
        val view = bridge.load(
            books = listOf(
                sortable("b1", "alpha"),
                sortable("b2", "", lastReadAt = null, progress = 0.1f, size = null),
                sortable("b3", "beta"),
            ),
            groupBooks = listOf(
                groupBook("b1", "alpha", "小说", "甲"),
                groupBook("b2", "beta", "小说", "乙"),
            ),
        )

        assertTrue(view.sortState is SortHostState.Degraded)
        assertEquals(1, view.sortMissing)
        assertEquals(listOf("alpha", "beta", ""), view.orderedNames)
    }

    @Test
    fun `null author under author kind lands in degraded fallback group`() {
        val bridge = bridge()
        bridge.load(
            books = listOf(sortable("b1", "alpha"), sortable("b2", "beta")),
            groupBooks = listOf(
                groupBook("b1", "alpha", "小说", "甲"),
                groupBook("b2", "beta", null, null),
            ),
        )
        val view = bridge.setGroupKind(GroupKind.AUTHOR)

        assertTrue(view.groupState is io.legado.app.core.host.shelfgroup.GroupHostState.Degraded)
        assertEquals(listOf("b2"), view.fallbackBookIds)
        assertTrue(view.groups.any { it.title == "佚名" })
    }

    @Test
    fun `data missing lands failed and later key switch rejected`() {
        val bridge = bridge()
        bridge.load(
            books = listOf(sortable("b1", "alpha")),
            groupBooks = listOf(groupBook("b1", "alpha", "小说", "甲")),
        )
        val missing = bridge.dataMissing("样例数据未就绪")

        assertTrue(missing.sortState is SortHostState.Failed)
        assertTrue(missing.groupState is io.legado.app.core.host.shelfgroup.GroupHostState.Failed)
        assertEquals("样例数据未就绪", missing.sortReason)

        val afterSwitch = bridge.setSortKey(SortKey.PROGRESS)
        assertTrue(afterSwitch.sortState is SortHostState.Failed)
        assertTrue(afterSwitch.sortReason != null)
        // 桥确实被调：事件累计 ≥2，被终端态驳回的事件计入 rejected。
        assertTrue(afterSwitch.sortStats.events >= 2)
        assertTrue(afterSwitch.sortStats.rejected >= 1)
    }
}
