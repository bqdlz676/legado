package io.legado.app.core.sort

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 书架多键排序纯函数单测：锁定六键正反排、置顶优先与组内次序、缺值落尾、手序兜底、
 * 稳定保序、五类边界 sealed 态、入参不被改写与确定性。纯 JVM，无 android / ui 依赖。
 */
class ShelfSortPlannerTest {

    /** 构造一本测试书：时间默认 100L，进度 0.5f，未置顶，未排手序。 */
    private fun entry(
        id: String,
        title: String = "书$id",
        author: String = "作者$id",
        lastReadTime: Long? = 100L,
        addedTime: Long? = 100L,
        progress: Float = 0.5f,
        manualOrder: Int? = null,
        pinned: Boolean = false,
    ) = ShelfSortEntry(
        id = id,
        title = title,
        author = author,
        lastReadTime = lastReadTime,
        addedTime = addedTime,
        progress = progress,
        manualOrder = manualOrder,
        pinned = pinned,
    )

    /** 取成功态 id 序列；非成功态直接抛 ClassCastException，假绿即被打断。 */
    private fun idsOf(result: ShelfSortResult): List<String> =
        (result as ShelfSortResult.Sorted).books.map { it.id }

    /** 拼排序请求：主键名 + 方向，可选次键 + 次键方向。 */
    private fun request(
        primary: String,
        primaryDir: SortDirection = SortDirection.DESC,
        secondary: String? = null,
        secondaryDir: SortDirection = SortDirection.ASC,
    ) = ShelfSortRequest(
        primaryKey = primary,
        primaryDirection = primaryDir,
        secondaryKey = secondary,
        secondaryDirection = secondaryDir,
    )

    @Test
    fun `last read key puts newer read time first`() {
        // 断言①：最近阅读键，降序，阅读时间大者在前。
        val older = entry("a", lastReadTime = 100L)
        val newer = entry("b", lastReadTime = 900L)
        val sorted = idsOf(ShelfSortPlanner.plan(listOf(older, newer), request("LAST_READ")))
        assertEquals(listOf("b", "a"), sorted)
    }

    @Test
    fun `added time key puts newer added first`() {
        // 断言②：加入时间键，降序，入库晚者在前。
        val old = entry("a", addedTime = 100L)
        val fresh = entry("b", addedTime = 900L)
        val sorted = idsOf(ShelfSortPlanner.plan(listOf(old, fresh), request("ADDED_TIME")))
        assertEquals(listOf("b", "a"), sorted)
    }

    @Test
    fun `title key sorts by title ascending`() {
        // 断言③：书名键，升序，字典序小者在前（ASCII 标题，码点序确定可复现）。
        val z = entry("a", title = "B-title")
        val c = entry("b", title = "A-title")
        val sorted = idsOf(
            ShelfSortPlanner.plan(listOf(z, c), request("TITLE", SortDirection.ASC)),
        )
        assertEquals(listOf("b", "a"), sorted)
    }

    @Test
    fun `author key sorts by author ascending`() {
        // 断言④：作者键，升序，字典序小者在前（ASCII 作者名，码点序确定可复现）。
        val au = entry("a", author = "author-b")
        val ai = entry("b", author = "author-a")
        val sorted = idsOf(
            ShelfSortPlanner.plan(listOf(au, ai), request("AUTHOR", SortDirection.ASC)),
        )
        assertEquals(listOf("b", "a"), sorted)
    }

    @Test
    fun `progress key puts higher progress first`() {
        // 断言⑤：进度键，降序，进度高者在前。
        val low = entry("a", progress = 0.2f)
        val high = entry("b", progress = 0.8f)
        val sorted = idsOf(ShelfSortPlanner.plan(listOf(low, high), request("PROGRESS")))
        assertEquals(listOf("b", "a"), sorted)
    }

    @Test
    fun `manual order key sorts by manual order ascending`() {
        // 断言⑥：手序键，升序，手序号小者在前。
        val later = entry("a", manualOrder = 5)
        val earlier = entry("b", manualOrder = 2)
        val sorted = idsOf(
            ShelfSortPlanner.plan(listOf(later, earlier), request("MANUAL_ORDER", SortDirection.ASC)),
        )
        assertEquals(listOf("b", "a"), sorted)
    }

    @Test
    fun `ascending direction puts smaller value first`() {
        // 断言⑦：升序方向在加入时间键上生效，时间小者在前。
        val fresh = entry("a", addedTime = 900L)
        val old = entry("b", addedTime = 100L)
        val sorted = idsOf(
            ShelfSortPlanner.plan(listOf(fresh, old), request("ADDED_TIME", SortDirection.ASC)),
        )
        assertEquals(listOf("b", "a"), sorted)
    }

    @Test
    fun `descending direction puts larger value first`() {
        // 断言⑧：降序方向在进度键上生效，进度大者在前。
        val low = entry("a", progress = 0.3f)
        val high = entry("b", progress = 0.9f)
        val sorted = idsOf(
            ShelfSortPlanner.plan(listOf(low, high), request("PROGRESS", SortDirection.DESC)),
        )
        assertEquals(listOf("b", "a"), sorted)
    }

    @Test
    fun `pinned books always come ahead of unpinned despite primary key`() {
        // 断言⑨：置顶优先——未置顶书阅读时间更新，仍排在置顶书之后。
        val unpinnedNew = entry("a", lastReadTime = 900L, pinned = false)
        val pinnedOld = entry("b", lastReadTime = 100L, pinned = true)
        val sorted = idsOf(
            ShelfSortPlanner.plan(listOf(unpinnedNew, pinnedOld), request("LAST_READ")),
        )
        assertEquals(listOf("b", "a"), sorted)
    }

    @Test
    fun `pinned group internally ordered by primary key`() {
        // 断言⑩：置顶书始终在最前，置顶组内部仍按主键（最近阅读降序）排，未置顶书殿后。
        val pinnedOld = entry("p1", lastReadTime = 100L, pinned = true)
        val pinnedNew = entry("p2", lastReadTime = 900L, pinned = true)
        val unpinned = entry("u", lastReadTime = 500L, pinned = false)
        val sorted = idsOf(
            ShelfSortPlanner.plan(listOf(pinnedOld, unpinned, pinnedNew), request("LAST_READ")),
        )
        assertEquals(listOf("p2", "p1", "u"), sorted)
    }

    @Test
    fun `missing read time falls to tail even in descending order`() {
        // 断言⑪：时间缺失排末位；降序时缺值也不得跑到最前。
        val missing = entry("a", lastReadTime = null)
        val middle = entry("b", lastReadTime = 500L)
        val newest = entry("c", lastReadTime = 900L)
        val sorted = idsOf(
            ShelfSortPlanner.plan(listOf(missing, middle, newest), request("LAST_READ")),
        )
        assertEquals(listOf("c", "b", "a"), sorted)
    }

    @Test
    fun `blank title falls to tail`() {
        // 断言⑫：书名为空白排末位；非空白按书名升序在前。
        val blank = entry("a", title = "   ")
        val first = entry("b", title = "A-title")
        val second = entry("c", title = "B-title")
        val sorted = idsOf(
            ShelfSortPlanner.plan(listOf(blank, second, first), request("TITLE", SortDirection.ASC)),
        )
        assertEquals(listOf("b", "c", "a"), sorted)
    }

    @Test
    fun `missing manual order falls back to added time within missing tier`() {
        // 断言⑬：手序缺失退入无手序层，层内按加入时间升序排；有手序者居前。
        val manual = entry("m", manualOrder = 3, addedTime = 10L)
        val missingOld = entry("x", manualOrder = null, addedTime = 100L)
        val missingNew = entry("y", manualOrder = null, addedTime = 900L)
        val sorted = idsOf(
            ShelfSortPlanner.plan(
                listOf(missingNew, manual, missingOld),
                request("MANUAL_ORDER", SortDirection.ASC),
            ),
        )
        assertEquals(listOf("m", "x", "y"), sorted)
    }

    @Test
    fun `secondary key breaks primary tie before original order`() {
        // 断言⑭：主键并列时次键生效——最近阅读并列，按书名升序分出先后。
        val titleB = entry("a", lastReadTime = 500L, title = "B-title")
        val titleA = entry("b", lastReadTime = 500L, title = "A-title")
        val sorted = idsOf(
            ShelfSortPlanner.plan(
                listOf(titleB, titleA),
                request("LAST_READ", SortDirection.DESC, "TITLE", SortDirection.ASC),
            ),
        )
        assertEquals(listOf("b", "a"), sorted)
    }

    @Test
    fun `all keys tied keeps original input order`() {
        // 断言⑮：主键、次键全部并列时按原输入次序保序，不依赖排序算法稳定性。
        val first = entry("a", lastReadTime = 500L, author = "同作者")
        val second = entry("b", lastReadTime = 500L, author = "同作者")
        val third = entry("c", lastReadTime = 500L, author = "同作者")
        val sorted = idsOf(
            ShelfSortPlanner.plan(
                listOf(first, second, third),
                request("LAST_READ", SortDirection.DESC, "AUTHOR", SortDirection.ASC),
            ),
        )
        assertEquals(listOf("a", "b", "c"), sorted)
    }

    @Test
    fun `empty book list yields empty shelf state`() {
        // 断言⑯：空列表落「空书架」态，不出空组壳、不造占位书。
        val result = ShelfSortPlanner.plan(emptyList(), request("LAST_READ"))
        assertEquals(ShelfSortResult.EmptyShelf, result)
    }

    @Test
    fun `unknown primary key name yields invalid key state`() {
        // 断言⑰：主键名解析不到六键枚举，落「键非法」态，原值保留备查。
        val book = entry("a")
        val result = ShelfSortPlanner.plan(listOf(book), request("NOT_A_KEY"))
        val invalid = result as ShelfSortResult.InvalidKey
        assertEquals("NOT_A_KEY", invalid.keyName)
    }

    @Test
    fun `unknown secondary key name yields invalid key state`() {
        // 断言⑱：次键名非法同样落「键非法」态，不静默回落。
        val book = entry("a")
        val result = ShelfSortPlanner.plan(
            listOf(book),
            request("TITLE", SortDirection.ASC, "NO_SUCH_KEY"),
        )
        val invalid = result as ShelfSortResult.InvalidKey
        assertEquals("NO_SUCH_KEY", invalid.keyName)
    }

    @Test
    fun `primary and secondary same key yields duplicate key state`() {
        // 断言⑲：主键与次键相同落「键重复」态，拒入不排。
        val book = entry("a")
        val result = ShelfSortPlanner.plan(
            listOf(book),
            request("TITLE", SortDirection.ASC, "TITLE", SortDirection.ASC),
        )
        val duplicate = result as ShelfSortResult.DuplicateKey
        assertEquals(ShelfSortKey.TITLE, duplicate.primary)
        assertEquals(ShelfSortKey.TITLE, duplicate.secondary)
    }

    @Test
    fun `duplicate manual order yields duplicate manual order state`() {
        // 断言⑳：手序键上出现重复手序号落「手序重复」态，重复 id 按输入先后列出。
        val first = entry("a", manualOrder = 7)
        val second = entry("b", manualOrder = 7)
        val result = ShelfSortPlanner.plan(
            listOf(first, second),
            request("MANUAL_ORDER", SortDirection.ASC),
        )
        val duplicate = result as ShelfSortResult.DuplicateManualOrder
        assertEquals(7, duplicate.manualOrder)
        assertEquals(listOf("a", "b"), duplicate.ids)
    }

    @Test
    fun `plan does not mutate input list`() {
        // 断言㉑：入参列表本身不被就地改写；排完后原列表 id 次序仍与传入时一致。
        val books = listOf(
            entry("a", lastReadTime = 100L),
            entry("b", lastReadTime = 900L),
            entry("c", lastReadTime = 500L),
        )
        val before = books.map { it.id }
        ShelfSortPlanner.plan(books, request("LAST_READ"))
        assertEquals(before, books.map { it.id })
    }

    @Test
    fun `repeated runs on same input produce identical sequence`() {
        // 断言㉒：纯函数确定性——同一输入跑两次，id 序列逐项一致，不抖动。
        val books = listOf(
            entry("a", lastReadTime = 500L, author = "author-b"),
            entry("b", lastReadTime = 500L, author = "author-a"),
            entry("c", lastReadTime = 100L, author = "author-a"),
        )
        val first = idsOf(
            ShelfSortPlanner.plan(
                books,
                request("LAST_READ", SortDirection.DESC, "AUTHOR", SortDirection.ASC),
            ),
        )
        val second = idsOf(
            ShelfSortPlanner.plan(
                books,
                request("LAST_READ", SortDirection.DESC, "AUTHOR", SortDirection.ASC),
            ),
        )
        assertEquals(first, second)
    }
}
