package io.legado.app.core.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架状态快照单测（纯 JVM，只用 org.junit，不引 Android / ui / Room 类型）。
 *
 * 对账口径（逐字回源 `core/src/main/java/io/legado/app/core/shelf/ShelfState.kt`）：
 * - `:90` `initial()` 首帧加载态工厂；
 * - `:106` `emptyGuided(orderKey, groupMode)` 空书架降级工厂；
 * - `:12` `ShelfLifecycle` 七态；`:53` `ShelfGuidance` 三态；`:40` `ShelfAnchor` 锚点；
 *   `:78` `ShelfState` 不可变 data class。
 *
 * 注意：加入 / 移除 / 重复加入 / 选中翻转等迁移动作不在本件上，归 [ShelfReducer] 纯函数，
 * 已由 `ShelfReducerTest` 覆盖；本件只测工厂字段值、枚举齐全性与快照结构相等性 / 不变性。
 * 每条用例标注「改哪一行生产代码会让它红」：生产件只读，本文件不改动它。
 */
class ShelfStateTest {

    private fun entry(id: String, title: String = id) = ShelfBookEntry(
        id = id,
        title = title,
        author = "作者$id",
        lastReadTime = 0L,
        addedTime = 0L,
        series = null,
        tags = emptyList(),
        progress = 0f,
        isNew = false,
    )

    @Test
    fun `首帧工厂初始态字段全部落默认值`() {
        // 红点：initial() 工厂任一字段改绑别的枚举 / 非空锚点 / 非空集合，本用例红。
        val state = ShelfState.initial()
        assertEquals(ShelfLifecycle.INIT_LOADING, state.lifecycle)
        assertEquals(ShelfOrderKey.LAST_READ, state.orderKey)
        assertEquals(ShelfGroupMode.NONE, state.groupMode)
        assertNull(state.anchor)
        assertTrue(state.selectedIds.isEmpty())
        assertTrue(state.books.isEmpty())
        assertEquals(ShelfGuidance.NONE, state.guidance)
    }

    @Test
    fun `空书架工厂保留传入的排序键与分组模式`() {
        // 红点：emptyGuided 若把 orderKey / groupMode 复位成默认值，传入值读不回，本用例红。
        val state = ShelfState.emptyGuided(ShelfOrderKey.TITLE, ShelfGroupMode.TAG)
        assertEquals(ShelfOrderKey.TITLE, state.orderKey)
        assertEquals(ShelfGroupMode.TAG, state.groupMode)
    }

    @Test
    fun `空书架工厂降级为空态带导入引导且集合清空`() {
        // 红点：lifecycle 未落 EMPTY、guidance 未落 IMPORT_LOCAL、或锚点 / 选中 / 书籍残留，本用例红。
        val state = ShelfState.emptyGuided(ShelfOrderKey.ADDED_TIME, ShelfGroupMode.SERIES)
        assertEquals(ShelfLifecycle.EMPTY, state.lifecycle)
        assertEquals(ShelfGuidance.IMPORT_LOCAL, state.guidance)
        assertNull(state.anchor)
        assertTrue(state.selectedIds.isEmpty())
        assertTrue(state.books.isEmpty())
    }

    @Test
    fun `生命周期枚举七态逐一名录齐全`() {
        // 红点：七态中任一被改名 / 删除 / 合并，entries 集合读不到对应常量，本用例红。
        val names = ShelfLifecycle.entries.map { it.name }.toSet()
        assertEquals(7, ShelfLifecycle.entries.size)
        assertEquals(
            setOf("CONTENT", "INIT_LOADING", "REFRESHING", "EMPTY", "ERROR", "DISABLED", "OFFLINE"),
            names,
        )
    }

    @Test
    fun `引导枚举三态逐一名录齐全`() {
        // 红点：三态中任一被改名 / 删除，entries 集合读不到对应常量，本用例红。
        val names = ShelfGuidance.entries.map { it.name }.toSet()
        assertEquals(3, ShelfGuidance.entries.size)
        assertEquals(setOf("NONE", "IMPORT_LOCAL", "DISCOVER_SOURCE"), names)
    }

    @Test
    fun `滚动锚点按索引与偏移结构相等`() {
        // 红点：ShelfAnchor 若改成 class 而非 data class（失去结构相等），同值两实例不等，本用例红；
        // offset 字段若被忽略进 equals，不同偏移也会被判等，本用例红。
        assertEquals(ShelfAnchor(3, 12), ShelfAnchor(3, 12))
        assertFalse(ShelfAnchor(3, 12) == ShelfAnchor(3, 9))
        assertFalse(ShelfAnchor(3, 12) == ShelfAnchor(4, 12))
    }

    @Test
    fun `状态快照同字段结构相等书籍不同则不等`() {
        // 红点：ShelfState 若失去 data class 结构相等性，同字段两实例不等，本用例红；
        // books 若被排除出 equals，不同书籍也会被判等，本用例红。
        val books = listOf(entry("a", "春秋"), entry("b", "周易"))
        val first = ShelfState(
            lifecycle = ShelfLifecycle.CONTENT,
            orderKey = ShelfOrderKey.LAST_READ,
            groupMode = ShelfGroupMode.NONE,
            anchor = ShelfAnchor(0, 5),
            selectedIds = setOf("a"),
            books = books,
            guidance = ShelfGuidance.NONE,
        )
        val second = first.copy()
        assertEquals(first, second)
        val otherBooks = listOf(entry("c", "尚书"))
        val third = first.copy(books = otherBooks)
        assertFalse(first == third)
    }

    @Test
    fun `快照原样保留书籍列表顺序与选中集合`() {
        // 红点：构造快照时若对 books 重排、或改写 selectedIds 集合，读出次序 / 集合与传入不符，本用例红。
        val books = listOf(entry("a", "春秋"), entry("b", "周易"), entry("c", "尚书"))
        val state = ShelfState(
            lifecycle = ShelfLifecycle.CONTENT,
            orderKey = ShelfOrderKey.TITLE,
            groupMode = ShelfGroupMode.NONE,
            anchor = ShelfAnchor(1, 0),
            selectedIds = setOf("b", "c"),
            books = books,
            guidance = ShelfGuidance.NONE,
        )
        assertEquals(listOf("a", "b", "c"), state.books.map { it.id })
        assertEquals(setOf("b", "c"), state.selectedIds)
    }
}
