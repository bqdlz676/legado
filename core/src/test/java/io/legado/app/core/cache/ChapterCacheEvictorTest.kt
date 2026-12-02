package io.legado.app.core.cache

import io.legado.app.core.cache.ChapterCacheEvictor.CacheItem
import io.legado.app.core.cache.ChapterCacheEvictor.EvictReason
import io.legado.app.core.cache.ChapterCacheEvictor.EvictRequest
import io.legado.app.core.cache.ChapterCacheEvictor.EvictVerdict
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [ChapterCacheEvictor] 章节缓存淘汰决策纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：LRU 顺序、保护窗口与收藏章不淘汰、水位线 0.9 停止、
 * 预取清单排除已缓存邻居、各非法输入走对应 sealed 分支、入参集合不被改写、同输入两次一致。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class ChapterCacheEvictorTest {

    /** 造一条缓存项：章序号 / 字节数 / 最近访问序。 */
    private fun item(ch: Int, bytes: Long, seq: Long): CacheItem = CacheItem(ch, bytes, seq)

    /** 造请求快照：默认预算 1000、当前章 5、预取 K=1、保护 N=1、无收藏。 */
    private fun request(
        items: List<CacheItem>,
        budget: Long = 1000L,
        current: Int = 5,
        k: Int = 1,
        n: Int = 1,
        favorites: Set<Int> = emptySet(),
    ): EvictRequest = EvictRequest(
        items = items,
        budgetBytes = budget,
        currentChapter = current,
        prefetchWindowK = k,
        protectWindowN = n,
        favoriteChapters = favorites,
    )

    @Test
    fun `LRU 顺序最久未用在前同序按章序号兜底`() {
        // 红点：排序键换成章序号或访问序倒序，淘汰顺序立刻错位。
        val items = listOf(
            item(ch = 1, bytes = 100, seq = 3),
            item(ch = 2, bytes = 100, seq = 1),
            item(ch = 3, bytes = 100, seq = 2),
            item(ch = 5, bytes = 200, seq = 10),
        )
        val result = ChapterCacheEvictor.decide(request(items, budget = 300L, current = 5, n = 0))
        val freed = result as EvictVerdict.Freed
        assertEquals(listOf(2, 3, 1), freed.evictions.map { it.chapterIndex })
        assertEquals(200L, freed.occupiedBytesAfter)
        assertEquals(EvictReason.OVER_WATERLINE, freed.evictions.first().reason)
    }

    @Test
    fun `保护窗口内章节永不淘汰`() {
        // 红点：保护判定漏掉距离比较，窗口内章会进淘汰队列。
        val items = listOf(
            item(ch = 0, bytes = 100, seq = 1),
            item(ch = 1, bytes = 100, seq = 1),
            item(ch = 2, bytes = 100, seq = 1),
            item(ch = 3, bytes = 400, seq = 2),
            item(ch = 4, bytes = 300, seq = 1),
        )
        val result = ChapterCacheEvictor.decide(request(items, budget = 500L, current = 1, n = 1))
        val freed = result as EvictVerdict.Freed
        assertEquals(listOf(4, 3), freed.evictions.map { it.chapterIndex })
        assertEquals(300L, freed.occupiedBytesAfter)
        assertEquals(emptyList<Int>(), freed.evictions.map { it.chapterIndex }.filter { it in 0..2 })
    }

    @Test
    fun `收藏章落在窗口外仍受保护`() {
        // 红点：收藏集判定被删，收藏章会按 LRU 被丢。
        val items = listOf(
            item(ch = 1, bytes = 200, seq = 1),
            item(ch = 2, bytes = 200, seq = 2),
            item(ch = 7, bytes = 400, seq = 3),
        )
        val result = ChapterCacheEvictor.decide(
            request(items, budget = 500L, current = 0, n = 0, favorites = setOf(7)),
        )
        val freed = result as EvictVerdict.Freed
        assertEquals(listOf(1, 2), freed.evictions.map { it.chapterIndex })
        assertEquals(400L, freed.occupiedBytesAfter)
        assertEquals(emptyList<Int>(), freed.evictions.map { it.chapterIndex }.filter { it == 7 })
    }

    @Test
    fun `未超硬预算时按水位线修剪原因记久未用`() {
        // 红点：水位线阈值放宽到预算整值，或原因枚举接反，停止时机与标签都会红。
        val items = listOf(
            item(ch = 10, bytes = 400, seq = 10),
            item(ch = 1, bytes = 300, seq = 1),
            item(ch = 2, bytes = 300, seq = 2),
        )
        val result = ChapterCacheEvictor.decide(request(items, budget = 1000L, current = 10, n = 0))
        val freed = result as EvictVerdict.Freed
        assertEquals(1, freed.evictions.size)
        assertEquals(700L, freed.occupiedBytesAfter)
        assertEquals(EvictReason.LRU_OLDEST, freed.evictions.first().reason)
        assertEquals("久未用", freed.evictions.first().reason.label)
    }

    @Test
    fun `预取清单只含前后各 K 章中未缓存的邻居`() {
        // 红点：预取范围越界、把已缓存章重复列出，清单集合即不相等。
        val items = listOf(item(ch = 5, bytes = 100, seq = 1), item(ch = 6, bytes = 100, seq = 2))
        val result = ChapterCacheEvictor.decide(request(items, current = 5, k = 2))
        val freed = result as EvictVerdict.Freed
        assertEquals(listOf(3, 4, 7), freed.prefetchChapters)
    }

    @Test
    fun `保护项合计超预算返回保护超额且不淘汰任何项`() {
        // 红点：保护超额仍走淘汰分支，或给出负超出量，本用例状态与数值同时红。
        val items = listOf(
            item(ch = 0, bytes = 400, seq = 1),
            item(ch = 1, bytes = 400, seq = 2),
            item(ch = 2, bytes = 400, seq = 3),
        )
        val result = ChapterCacheEvictor.decide(request(items, budget = 1000L, current = 1, n = 1))
        val overflow = result as EvictVerdict.ProtectedOverflow
        assertEquals(1200L, overflow.protectedBytes)
        assertEquals(200L, overflow.overBudgetBytes)
    }

    @Test
    fun `预算非正数落预算非法态`() {
        // 红点：预算 0 或负数被当成正常预算参与比较，本用例类型断言红。
        val items = listOf(item(ch = 1, bytes = 100, seq = 1))
        val zero = ChapterCacheEvictor.decide(request(items, budget = 0L))
        assertEquals(EvictVerdict.InvalidBudget::class, zero::class)
        val negative = ChapterCacheEvictor.decide(request(items, budget = -50L))
        assertEquals(EvictVerdict.InvalidBudget::class, negative::class)
    }

    @Test
    fun `缓存项字节为负落项非法态`() {
        // 红点：负字节被计入占用合计，非法项分支不会触发。
        val items = listOf(item(ch = 1, bytes = -1L, seq = 1))
        val result = ChapterCacheEvictor.decide(request(items))
        val invalid = result as EvictVerdict.InvalidItem
        assertEquals(1, invalid.chapterIndex)
        assertEquals(-1L, invalid.bytes)
    }

    @Test
    fun `当前章未缓存仍正常返回并留痕`() {
        // 红点：当前章查不到时抛异常或返回空结论，本用例类型与留痕断言红。
        val items = listOf(item(ch = 5, bytes = 100, seq = 1))
        val result = ChapterCacheEvictor.decide(request(items, current = 99))
        val freed = result as EvictVerdict.Freed
        assertEquals(false, freed.currentChapterCached)
        assertEquals("当前章未缓存", freed.note)
    }

    @Test
    fun `单章字节超预算落单章超预算态`() {
        // 红点：单章超预算被并入普通淘汰，状态判定红。
        val items = listOf(item(ch = 1, bytes = 1500L, seq = 1))
        val result = ChapterCacheEvictor.decide(request(items, budget = 1000L))
        val over = result as EvictVerdict.SingleChapterOverBudget
        assertEquals(1, over.chapterIndex)
        assertEquals(1500L, over.bytes)
        assertEquals(1000L, over.budgetBytes)
    }

    @Test
    fun `K 或 N 为负落窗口非法态`() {
        // 红点：负窗口被当成 0 参与范围计算，非法分支不触发。
        val items = listOf(item(ch = 1, bytes = 100, seq = 1))
        val badK = ChapterCacheEvictor.decide(request(items, k = -1))
        assertEquals(EvictVerdict.InvalidWindow::class, badK::class)
        val badN = ChapterCacheEvictor.decide(request(items, n = -1))
        assertEquals(EvictVerdict.InvalidWindow::class, badN::class)
    }

    @Test
    fun `入参清单与收藏集不被就地修改`() {
        // 红点：件内把入参 list / set 排序或改写，调用方原集合会被掏空或改序。
        val list = mutableListOf(
            item(ch = 2, bytes = 200, seq = 2),
            item(ch = 1, bytes = 200, seq = 1),
            item(ch = 5, bytes = 300, seq = 10),
        )
        val favs = mutableSetOf(7)
        val snapshotList = list.toList()
        val snapshotFavs = favs.toSet()
        ChapterCacheEvictor.decide(request(list, budget = 500L, current = 5, n = 0, favorites = favs))
        assertEquals(snapshotList, list.toList())
        assertEquals(snapshotFavs, favs.toSet())
    }

    @Test
    fun `同输入两次决策逐序一致`() {
        // 红点：结论依赖哈希迭代序或就地状态，两次返回会不等。
        val items = listOf(
            item(ch = 1, bytes = 100, seq = 3),
            item(ch = 2, bytes = 100, seq = 1),
            item(ch = 5, bytes = 200, seq = 10),
        )
        val first = ChapterCacheEvictor.decide(request(items, budget = 300L, current = 5, n = 0))
        val second = ChapterCacheEvictor.decide(request(items, budget = 300L, current = 5, n = 0))
        assertEquals(first, second)
    }

    @Test
    fun `预取邻居不含当前章本身`() {
        // 红点：把当前章自己塞进预取清单，翻章链路会重复下载已在读章。
        val items = listOf(item(ch = 1, bytes = 100, seq = 1))
        val result = ChapterCacheEvictor.decide(request(items, current = 5, k = 1))
        val freed = result as EvictVerdict.Freed
        assertEquals(listOf(4, 6), freed.prefetchChapters)
        assertEquals(false, freed.prefetchChapters.contains(5))
    }

    @Test
    fun `访问序相同时按章序号升序兜底排序`() {
        // 红点：同序时退化为不稳定序，章 1 与章 3 的先后会随机翻转。
        val items = listOf(
            item(ch = 3, bytes = 100, seq = 5),
            item(ch = 1, bytes = 100, seq = 5),
            item(ch = 5, bytes = 200, seq = 10),
        )
        val result = ChapterCacheEvictor.decide(request(items, budget = 300L, current = 5, n = 0))
        val freed = result as EvictVerdict.Freed
        assertEquals(listOf(1, 3), freed.evictions.map { it.chapterIndex })
    }
}
