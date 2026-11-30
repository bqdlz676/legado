package io.legado.app.core.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 排序 / 分组纯函数单测：锁定稳定排序、同键并列不抖动、分组兜底规则。
 * 纯 JVM，无 android / ui 依赖。
 */
class ShelfOrderPolicyTest {

    private fun entry(
        id: String,
        title: String = id,
        author: String = "作者$id",
        lastReadTime: Long = 0L,
        addedTime: Long = 0L,
        series: String? = null,
        tags: List<String> = emptyList(),
    ) = ShelfBookEntry(
        id = id,
        title = title,
        author = author,
        lastReadTime = lastReadTime,
        addedTime = addedTime,
        series = series,
        tags = tags,
        progress = 0f,
        isNew = false,
    )

    @Test
    fun `last read order puts newer read time first`() {
        // 断言①：最近阅读降序，time 大者在前。
        val older = entry("a", lastReadTime = 100L)
        val newer = entry("b", lastReadTime = 900L)
        val sorted = ShelfOrderPolicy.sort(listOf(older, newer), ShelfOrderKey.LAST_READ)
        assertEquals(listOf("b", "a"), sorted.map { it.id })
    }

    @Test
    fun `added time order puts newer added first`() {
        // 断言②：添加时间降序，入库晚者在前。
        val old = entry("a", addedTime = 100L)
        val fresh = entry("b", addedTime = 900L)
        val sorted = ShelfOrderPolicy.sort(listOf(old, fresh), ShelfOrderKey.ADDED_TIME)
        assertEquals(listOf("b", "a"), sorted.map { it.id })
    }

    @Test
    fun `title order sorts by title ascending`() {
        // 断言③：书名升序，字典序小者在前（ASCII 标题，码点序确定可复现）。
        val z = entry("a", title = "B-title")
        val c = entry("b", title = "A-title")
        val sorted = ShelfOrderPolicy.sort(listOf(z, c), ShelfOrderKey.TITLE)
        assertEquals(listOf("b", "a"), sorted.map { it.id })
    }

    @Test
    fun `author order sorts by author ascending`() {
        // 断言④：作者升序（ASCII 作者名，码点序确定可复现）。
        val au = entry("a", author = "author-b")
        val ai = entry("b", author = "author-a")
        val sorted = ShelfOrderPolicy.sort(listOf(au, ai), ShelfOrderKey.AUTHOR)
        assertEquals(listOf("b", "a"), sorted.map { it.id })
    }

    @Test
    fun `equal primary key keeps original relative order (stable sort)`() {
        // 断言⑤：主键并列时保持输入原相对顺序（稳定排序），不互相抖动。
        val first = entry("a", lastReadTime = 500L)
        val second = entry("b", lastReadTime = 500L)
        val third = entry("c", lastReadTime = 500L)
        val sorted = ShelfOrderPolicy.sort(listOf(first, second, third), ShelfOrderKey.LAST_READ)
        assertEquals(listOf("a", "b", "c"), sorted.map { it.id })
    }

    @Test
    fun `tie broken deterministically by id so repeated runs do not jitter`() {
        // 断言⑥：同键并列按 id 字典序兜底；同一输入跑两次结果逐位一致。
        val b = entry("b", lastReadTime = 500L)
        val a = entry("a", lastReadTime = 500L)
        val first = ShelfOrderPolicy.sort(listOf(b, a), ShelfOrderKey.LAST_READ)
        val second = ShelfOrderPolicy.sort(listOf(b, a), ShelfOrderKey.LAST_READ)
        assertEquals(listOf("a", "b"), first.map { it.id })
        assertEquals(first.map { it.id }, second.map { it.id })
    }

    @Test
    fun `none group mode puts all books into one group`() {
        // 断言⑦：无分组模式整书单组，组名为 GROUP_NONE。
        val books = listOf(entry("a"), entry("b"))
        val groups = ShelfOrderPolicy.group(books, ShelfGroupMode.NONE)
        assertEquals(1, groups.size)
        assertEquals(listOf(ShelfOrderPolicy.GROUP_NONE), groups.keys.toList())
        assertEquals(listOf("a", "b"), groups[ShelfOrderPolicy.GROUP_NONE]!!.map { it.id })
    }

    @Test
    fun `blank series falls back to no-series group`() {
        // 断言⑧：系列为 null / 空白回落「未分系列」。
        val noSeries = entry("a", series = null)
        val blankSeries = entry("b", series = "  ")
        val withSeries = entry("c", series = "红楼系列")
        val groups = ShelfOrderPolicy.group(listOf(noSeries, blankSeries, withSeries), ShelfGroupMode.SERIES)
        assertEquals(2, groups.size)
        assertEquals(setOf("a", "b"), groups[ShelfOrderPolicy.GROUP_NO_SERIES]!!.map { it.id }.toSet())
        assertEquals(listOf("c"), groups["红楼系列"]!!.map { it.id })
    }

    @Test
    fun `tag group puts multi-tag book into several groups and untagged fall back`() {
        // 断言⑨：一书多标签进多个标签组；无标签回落「未标签」；书籍不丢。
        val multi = entry("a", tags = ["诗词", "唐宋"])
        val untagged = entry("b", tags = emptyList())
        val groups = ShelfOrderPolicy.group(listOf(multi, untagged), ShelfGroupMode.TAG)
        assertTrue(groups.containsKey("诗词"))
        assertTrue(groups.containsKey("唐宋"))
        assertEquals(listOf("a"), groups["诗词"]!!.map { it.id })
        assertEquals(listOf("b"), groups[ShelfOrderPolicy.GROUP_NO_TAG]!!.map { it.id })
        val allGrouped = groups.values.flatten().map { it.id }.toSet()
        assertEquals(setOf("a", "b"), allGrouped)
    }

    @Test
    fun `empty book list yields empty group map without empty shell group`() {
        // 断言⑩：空列表分组返回空 Map，不留空组壳（内核不出空白态）。
        val groups = ShelfOrderPolicy.group(emptyList(), ShelfGroupMode.NONE)
        assertTrue(groups.isEmpty())
    }
}
