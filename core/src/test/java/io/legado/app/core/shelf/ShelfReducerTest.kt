package io.legado.app.core.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架迁移器单测：锁定排序 / 分组切换、锚点恢复与越界裁剪、删除重算、空集降级。
 * 纯 JVM，无 android / ui 依赖；断言针对真实状态值，无恒真断言。
 */
class ShelfReducerTest {

    private fun entry(
        id: String,
        title: String = id,
        author: String = "作者$id",
        lastReadTime: Long = 0L,
        addedTime: Long = 0L,
        tags: List<String> = emptyList(),
    ) = ShelfBookEntry(
        id = id,
        title = title,
        author = author,
        lastReadTime = lastReadTime,
        addedTime = addedTime,
        series = null,
        tags = tags,
        progress = 0f,
        isNew = false,
    )

    private fun state(
        books: List<ShelfBookEntry>,
        anchor: ShelfAnchor? = null,
        selected: Set<String> = emptySet(),
        lifecycle: ShelfLifecycle = ShelfLifecycle.CONTENT,
        orderKey: ShelfOrderKey = ShelfOrderKey.LAST_READ,
    ) = ShelfState(
        lifecycle = lifecycle,
        orderKey = orderKey,
        groupMode = ShelfGroupMode.NONE,
        anchor = anchor,
        selectedIds = selected,
        books = books,
        guidance = ShelfGuidance.NONE,
    )

    @Test
    fun `switching order remaps anchor to same book id in new order`() {
        // 断言①：切排序后锚点按书 id 恢复到新位置，不留在旧索引上。
        // LAST_READ 次序：b(900) > c(500) > a(100)；锚点 index=0 指向 b。
        val books = listOf(
            entry("b", title = "Bravo", lastReadTime = 900L),
            entry("c", title = "Charlie", lastReadTime = 500L),
            entry("a", title = "Alpha", lastReadTime = 100L),
        )
        val old = state(books, anchor = ShelfAnchor(0, 12))
        val next = ShelfReducer.reduce(old, ShelfAction.SetOrderKey(ShelfOrderKey.TITLE))
        // TITLE 升序：Alpha(a)、Bravo(b)、Charlie(c)；b 落到 index=1。
        assertEquals(listOf("a", "b", "c"), next.books.map { it.id })
        assertEquals(1, next.anchor!!.index)
        assertEquals(12, next.anchor!!.offset)
    }

    @Test
    fun `switching group mode keeps books and anchor intact`() {
        // 断言②：切分组模式不改书籍集合，也不动锚点。
        val books = listOf(entry("a", tags = listOf("诗词")), entry("b"))
        val old = state(books, anchor = ShelfAnchor(1, 0))
        val next = ShelfReducer.reduce(old, ShelfAction.SetGroupMode(ShelfGroupMode.TAG))
        assertEquals(old.books.map { it.id }, next.books.map { it.id })
        assertEquals(old.anchor, next.anchor)
        assertEquals(ShelfGroupMode.TAG, next.groupMode)
    }

    @Test
    fun `restored anchor out of range is clamped to last index`() {
        // 断言③：外部恢复锚点越界被裁剪到末位，不越界。
        val books = listOf(entry("a"), entry("b"), entry("c"))
        val old = state(books)
        val next = ShelfReducer.reduce(old, ShelfAction.RestoreAnchor(ShelfAnchor(99, 7)))
        assertEquals(2, next.anchor!!.index)
        assertEquals(7, next.anchor!!.offset)
    }

    @Test
    fun `restore anchor null on empty collection`() {
        // 断言④：空集合下恢复锚点落 null，不保留越界索引。
        val old = state(emptyList())
        val next = ShelfReducer.reduce(old, ShelfAction.RestoreAnchor(ShelfAnchor(3, 0)))
        assertNull(next.anchor)
    }

    @Test
    fun `delete middle book shifts anchor forward by one`() {
        // 断言⑤：删中间项，锚点在其后则前移一位。
        val books = listOf(entry("a"), entry("b"), entry("c"))
        val old = state(books, anchor = ShelfAnchor(2, 5))
        val next = ShelfReducer.reduce(old, ShelfAction.DeleteBook("b"))
        assertEquals(listOf("a", "c"), next.books.map { it.id })
        assertEquals(1, next.anchor!!.index)
    }

    @Test
    fun `delete last book clamps anchor to new last index without going out of range`() {
        // 断言⑥：删末项，锚点收敛到新末位，不越界。
        val books = listOf(entry("a"), entry("b"), entry("c"))
        val old = state(books, anchor = ShelfAnchor(2, 5))
        val next = ShelfReducer.reduce(old, ShelfAction.DeleteBook("c"))
        assertEquals(listOf("a", "b"), next.books.map { it.id })
        assertEquals(1, next.anchor!!.index)
        assertTrue(next.anchor!!.index < next.books.size)
    }

    @Test
    fun `delete removes book from selection set`() {
        // 断言⑦：删除后选中集合同步移除被删书。
        val books = listOf(entry("a"), entry("b"))
        val old = state(books, selected = setOf("a", "b"))
        val next = ShelfReducer.reduce(old, ShelfAction.DeleteBook("b"))
        assertEquals(setOf("a"), next.selectedIds)
    }

    @Test
    fun `refresh with empty list degrades to guided empty state and never null`() {
        // 断言⑧：空集降级 EMPTY，带导入引导；锚点 / 选中清空；状态本身非 null（不许空白态）。
        val books = listOf(entry("a"), entry("b"))
        val old = state(books, anchor = ShelfAnchor(1, 0), selected = setOf("a"))
        val next = ShelfReducer.reduce(
            old,
            ShelfAction.Refresh(emptyList(), ShelfLifecycle.CONTENT),
        )
        assertEquals(ShelfLifecycle.EMPTY, next.lifecycle)
        assertEquals(ShelfGuidance.IMPORT_LOCAL, next.guidance)
        assertNull(next.anchor)
        assertTrue(next.selectedIds.isEmpty())
        assertTrue(next.books.isEmpty())
        // 状态快照是合法对象，不是 null。
        assertFalse(next === old)
    }

    @Test
    fun `deleting the last book degrades to guided empty state`() {
        // 断言⑨：删光最后一本 → EMPTY + 引导，锚点落 null。
        val old = state(listOf(entry("a")), anchor = ShelfAnchor(0, 0), selected = setOf("a"))
        val next = ShelfReducer.reduce(old, ShelfAction.DeleteBook("a"))
        assertEquals(ShelfLifecycle.EMPTY, next.lifecycle)
        assertEquals(ShelfGuidance.IMPORT_LOCAL, next.guidance)
        assertNull(next.anchor)
        assertTrue(next.selectedIds.isEmpty())
    }

    @Test
    fun `deleting unknown book is idempotent and state unchanged`() {
        // 断言⑩：重复删不存在的书不崩、状态原样返回（幂等）。
        val books = listOf(entry("a"), entry("b"))
        val old = state(books, anchor = ShelfAnchor(1, 3), selected = setOf("a"))
        val next = ShelfReducer.reduce(old, ShelfAction.DeleteBook("ghost"))
        assertEquals(old, next)
    }

    @Test
    fun `toggle select adds then removes and ignores unknown book`() {
        // 断言⑪：选中加入 / 移除闭环；选中不存在的书动作被忽略。
        val books = listOf(entry("a"), entry("b"))
        val old = state(books)
        val added = ShelfReducer.reduce(old, ShelfAction.ToggleSelect("a"))
        assertEquals(setOf("a"), added.selectedIds)
        val removed = ShelfReducer.reduce(added, ShelfAction.ToggleSelect("a"))
        assertTrue(removed.selectedIds.isEmpty())
        val ignored = ShelfReducer.reduce(removed, ShelfAction.ToggleSelect("ghost"))
        assertTrue(ignored.selectedIds.isEmpty())
    }

    @Test
    fun `switching order keeps the book id set intact`() {
        // 断言⑫：排序只改次序，不增删书籍。
        val books = listOf(
            entry("a", title = "春秋", lastReadTime = 100L),
            entry("b", title = "周易", lastReadTime = 900L),
            entry("c", title = "尚书", lastReadTime = 500L),
        )
        val old = state(books)
        val next = ShelfReducer.reduce(old, ShelfAction.SetOrderKey(ShelfOrderKey.AUTHOR))
        assertEquals(old.books.map { it.id }.toSet(), next.books.map { it.id }.toSet())
    }

    @Test
    fun `refresh intersects selection with live book ids`() {
        // 断言⑬：回流后已不存在的选中被剔除，现存选中保留。
        val old = state(listOf(entry("a"), entry("b")), selected = setOf("a", "ghost"))
        val next = ShelfReducer.reduce(
            old,
            ShelfAction.Refresh(listOf(entry("a"), entry("c")), ShelfLifecycle.CONTENT),
        )
        assertEquals(setOf("a"), next.selectedIds)
        assertEquals(ShelfLifecycle.CONTENT, next.lifecycle)
        assertEquals(ShelfGuidance.NONE, next.guidance)
    }

    @Test
    fun `retry leaves anchor in place and returns to loading`() {
        // 断言⑭：重试回首帧加载态，锚点保留待回流再映射。
        val books = listOf(entry("a"), entry("b"))
        val old = state(books, anchor = ShelfAnchor(1, 9), lifecycle = ShelfLifecycle.ERROR)
        val next = ShelfReducer.reduce(old, ShelfAction.Retry)
        assertEquals(ShelfLifecycle.INIT_LOADING, next.lifecycle)
        assertEquals(old.anchor, next.anchor)
    }
}
