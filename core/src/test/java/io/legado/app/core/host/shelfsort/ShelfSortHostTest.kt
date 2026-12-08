package io.legado.app.core.host.shelfsort

import io.legado.app.core.host.shelfsort.SortableBook
import io.legado.app.core.host.shelfsort.SortEvent
import io.legado.app.core.host.shelfsort.SortHostState
import io.legado.app.core.host.shelfsort.SortKey
import io.legado.app.core.host.shelfsort.SortMark
import io.legado.app.core.host.shelfsort.SortOrder
import io.legado.app.core.host.shelfsort.ShelfSortHost
import io.legado.app.core.host.shelfsort.ShelfSortStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfsort 排序状态机纯 JVM 单测。
 *
 * 判据回源派单 §3：四键位比较、缺失排末尾不计比较、稳定排序、越界钳制、
 * 方向翻转与复位、四态显式。断言按有序列表全等比对，改坏即红。
 */
class ShelfSortHostTest {

    private fun book(
        id: String,
        name: String = "",
        lastReadAt: Long? = null,
        progress: Float? = null,
        sizeBytes: Long? = null,
    ) = SortableBook(id, name, lastReadAt, progress, sizeBytes)

    private fun sortedOf(result: SortResult): List<SortableBook> = when (result.state) {
        is SortHostState.Ready -> result.state.sorted
        is SortHostState.Degraded -> result.state.sorted
        is SortHostState.Empty -> result.state.sorted
        is SortHostState.Failed -> error("回执不应为 Failed：${result.state}")
    }

    private fun stateOf(result: SortResult) = when (result.state) {
        is SortHostState.Ready -> result.state.state
        is SortHostState.Degraded -> result.state.state
        is SortHostState.Empty -> result.state.state
        is SortHostState.Failed -> error("回执不应为 Failed")
    }

    private fun hostWith(books: List<SortableBook>): ShelfSortHost {
        val host = ShelfSortHost()
        host.accept(SortEvent.DataReady(books))
        return host
    }

    // §3 判据 1 · 书名键：code point 逐字升序。
    @Test
    fun `name key sorts ascending by code point`() {
        val books = listOf(book("b1", name = "乙"), book("b2", name = "甲"), book("b3", name = "丁"))
        val result = hostWith(books).accept(SortEvent.SetKey(SortKey.NAME))
        // 码点序：丁 U+4E01 < 乙 U+4E59 < 甲 U+7532
        assertEquals(listOf("b3", "b1", "b2"), sortedOf(result).map { it.id })
    }

    // §3 判据 1 · 最近阅读键：默认降序，最近读在前。
    @Test
    fun `recent read key defaults to descending`() {
        val books = listOf(book("b1", lastReadAt = 100), book("b2", lastReadAt = 300), book("b3", lastReadAt = 200))
        val result = hostWith(books).accept(SortEvent.SetKey(SortKey.RECENT_READ))
        assertEquals(listOf("b2", "b3", "b1"), sortedOf(result).map { it.id })
        assertEquals(SortOrder.DESC, stateOf(result).order)
    }

    // §3 判据 5 · ToggleOrder 只翻转方向，键位保持不变。
    @Test
    fun `toggle order flips direction only and keeps key`() {
        val books = listOf(book("b1", lastReadAt = 100), book("b2", lastReadAt = 300))
        val host = hostWith(books)
        host.accept(SortEvent.SetKey(SortKey.RECENT_READ))
        val flipped = host.accept(SortEvent.ToggleOrder)
        assertEquals(SortKey.RECENT_READ, stateOf(flipped).key)
        assertEquals(SortOrder.ASC, stateOf(flipped).order)
        assertEquals(listOf("b1", "b2"), sortedOf(flipped).map { it.id })
    }

    // §3 判据 1 · 进度键：按 0..1 升序。
    @Test
    fun `progress key sorts ascending`() {
        val books = listOf(
            book("b1", progress = 0.2f),
            book("b2", progress = 0.9f),
            book("b3", progress = 0.5f),
        )
        val result = hostWith(books).accept(SortEvent.SetKey(SortKey.PROGRESS))
        assertEquals(listOf("b1", "b3", "b2"), sortedOf(result).map { it.id })
    }

    // §3 判据 1 · 体积键：按字节升序。
    @Test
    fun `size key sorts ascending by bytes`() {
        val books = listOf(book("b1", sizeBytes = 5), book("b2", sizeBytes = 12), book("b3", sizeBytes = 1))
        val result = hostWith(books).accept(SortEvent.SetKey(SortKey.SIZE))
        assertEquals(listOf("b3", "b1", "b2"), sortedOf(result).map { it.id })
    }

    // §3 判据 2 · 缺失时间戳排末尾；降序也不把缺失提到前面。
    @Test
    fun `missing recent read stays last under descending order`() {
        val books = listOf(book("b1", lastReadAt = 300), book("b2"), book("b3", lastReadAt = 100))
        val result = hostWith(books).accept(SortEvent.SetKey(SortKey.RECENT_READ))
        assertEquals(listOf("b1", "b3", "b2"), sortedOf(result).map { it.id })
    }

    // §3 判据 2 · 缺失进度 / 体积排末尾，缺失条数计入 missing。
    @Test
    fun `missing progress and size go last and counted`() {
        val books = listOf(
            book("b1", progress = 0.7f),
            book("b2"),
            book("b3", progress = 0.2f),
        )
        val result = hostWith(books).accept(SortEvent.SetKey(SortKey.PROGRESS))
        assertEquals(listOf("b3", "b1", "b2"), sortedOf(result).map { it.id })
        val degraded = result.state as SortHostState.Degraded
        assertEquals(1, degraded.missing)
    }

    // §3 判据 3 · 稳定排序：同名等值元素保持输入序。
    @Test
    fun `equal elements keep input order stably`() {
        val books = listOf(
            book("b1", name = "同名"),
            book("b2", name = "同名"),
            book("b3", name = "同名"),
        )
        val result = hostWith(books).accept(SortEvent.SetKey(SortKey.NAME))
        assertEquals(listOf("b1", "b2", "b3"), sortedOf(result).map { it.id })
    }

    // §3 判据 4 · 进度越界钳到 [0,1]，不滤掉；钳制标记与条数如实上报。
    @Test
    fun `out of range progress is clamped not filtered`() {
        val books = listOf(
            book("b1", progress = 1.5f),
            book("b2", progress = -0.2f),
            book("b3", progress = 0.4f),
        )
        val result = hostWith(books).accept(SortEvent.SetKey(SortKey.PROGRESS))
        assertEquals(SortMark.CLAMPED, result.mark)
        assertEquals(listOf("b2", "b3", "b1"), sortedOf(result).map { it.id })
        val ready = result.state as SortHostState.Ready
        assertEquals(2, ready.clamped)
        assertEquals(0f, sortedOf(result).first { it.id == "b2" }.progress)
    }

    @Test
    fun `non finite progress falls back to zero in compare`() {
        val books = listOf(
            book("b1", progress = Float.NaN),
            book("b2", progress = 0.4f),
            book("b3", progress = Float.POSITIVE_INFINITY),
        )
        val result = hostWith(books).accept(SortEvent.SetKey(SortKey.PROGRESS))
        // NaN / ±∞ 归 0 兜底，不顶到端部：两个坏进度按 0 排在 0.4 之前，保持并列在前。
        val ids = sortedOf(result).map { it.id }
        assertTrue(ids.indexOf("b1") < ids.indexOf("b2"))
        assertTrue(ids.indexOf("b3") < ids.indexOf("b2"))
        val ready = result.state as SortHostState.Ready
        assertEquals(0, ready.missing)
    }

    // §3 判据 5 · Reset 回到 NAME + ASC，已加载书籍保留。
    @Test
    fun `reset restores name key and ascending order`() {
        val books = listOf(book("b1", name = "乙", lastReadAt = 100), book("b2", name = "甲", lastReadAt = 300))
        val host = hostWith(books)
        host.accept(SortEvent.SetKey(SortKey.RECENT_READ))
        val reset = host.accept(SortEvent.Reset)
        assertEquals(SortKey.NAME, stateOf(reset).key)
        assertEquals(SortOrder.ASC, stateOf(reset).order)
        // NAME 按 codePoint 比较：乙(U+4E59) < 甲(U+7532)，故 b1(乙) 在前。
        assertEquals(listOf("b1", "b2"), sortedOf(reset).map { it.id })
    }

    // §3 判据 6 · 零书进入 Empty 态，列表为空而非 null。
    @Test
    fun `empty list yields empty state`() {
        val result = hostWith(emptyList()).accept(SortEvent.SetKey(SortKey.NAME))
        assertTrue(result.state is SortHostState.Empty)
        assertTrue(sortedOf(result).isEmpty())
    }

    // §3 判据 6 · DataMissing 进入 Failed 态并携带原因。
    @Test
    fun `data missing yields failed state with reason`() {
        val host = ShelfSortHost()
        val result = host.accept(SortEvent.DataMissing("书架离线"))
        assertTrue(result.state is SortHostState.Failed)
        assertEquals("书架离线", (result.state as SortHostState.Failed).reason)
    }

    // §3 判据 6 · 有缺失字段进 Degraded，字段齐备进 Ready。
    @Test
    fun `degraded when missing and ready when complete`() {
        val degraded = hostWith(listOf(book("b1", progress = 0.3f), book("b2")))
            .accept(SortEvent.SetKey(SortKey.PROGRESS))
        assertTrue(degraded.state is SortHostState.Degraded)
        val ready = hostWith(listOf(book("b1", progress = 0.3f), book("b2", progress = 0.8f)))
            .accept(SortEvent.SetKey(SortKey.PROGRESS))
        assertTrue(ready.state is SortHostState.Ready)
    }

    // 对账：缺失条数与 null 个数一致；Empty 基线与实测快照不同对象。
    @Test
    fun `missing count matches null entries and baseline distinct`() {
        val books = listOf(book("b1", sizeBytes = 1), book("b2"), book("b3"), book("b4", sizeBytes = 9))
        val result = hostWith(books).accept(SortEvent.SetKey(SortKey.SIZE))
        val degraded = result.state as SortHostState.Degraded
        assertEquals(2, degraded.missing)
        assertFalse(ShelfSortStats.Empty === hostWith(books).stats())
        assertEquals(0, ShelfSortStats.Empty.snapshot()["clamped"])
    }

    // 对账：事件总数如实累计；Failed 态后续事件被驳回且不改键位。
    @Test
    fun `failed state guards later events`() {
        val host = ShelfSortHost()
        host.accept(SortEvent.DataMissing("断网"))
        val result = host.accept(SortEvent.SetKey(SortKey.SIZE))
        assertEquals(SortMark.INVALID, result.mark)
        assertTrue(result.state is SortHostState.Failed)
        assertTrue(host.stats().events >= 2)
        assertTrue(host.stats().invalid >= 1)
    }
}
