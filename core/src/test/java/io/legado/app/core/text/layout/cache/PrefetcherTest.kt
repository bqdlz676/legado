package io.legado.app.core.text.layout.cache

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 预取窗口单测：跳过已缓存、首章左侧越界裁剪、末章右侧越界裁剪。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class PrefetcherTest {

    /** 章节序号 → 总页数：0 章 3 页、1 章 2 页、2 章 4 页。 */
    private val counts = mapOf(0 to 3, 1 to 2, 2 to 4)

    /** ⑤ 预取窗口跳过已缓存：已缓存的 (0,0) 不出现在待算清单。 */
    @Test
    fun `prefetch window skips cached refs`() {
        val prefetcher = Prefetcher(window = 2)

        val targets = prefetcher.plan(
            current = PageRef(0, 1),
            pageCounts = counts,
            cached = setOf(PageRef(0, 0)),
        )

        assertEquals(listOf(PageRef(0, 2), PageRef(1, 0)), targets)
    }

    /** ⑥ 首章向左越界：负序号邻居不存在，只返回章内存在页。 */
    @Test
    fun `first chapter left boundary clips to existing pages`() {
        val prefetcher = Prefetcher(window = 2)

        val targets = prefetcher.plan(
            current = PageRef(0, 0),
            pageCounts = counts,
            cached = emptySet(),
        )

        assertEquals(listOf(PageRef(0, 1), PageRef(0, 2)), targets)
        assertTrue(targets.all { it.chapterIndex == 0 && it.pageOrdinal >= 0 })
    }

    /** ⑦ 末章向右越界：后继章不存在，只返回章内存在页。 */
    @Test
    fun `last chapter right boundary clips to existing pages`() {
        val prefetcher = Prefetcher(window = 2)

        val targets = prefetcher.plan(
            current = PageRef(2, 3),
            pageCounts = counts,
            cached = emptySet(),
        )

        assertEquals(listOf(PageRef(2, 2), PageRef(2, 1)), targets)
        assertTrue(targets.all { it.chapterIndex == 2 && it.pageOrdinal in 0 until counts.getValue(2) })
    }
}
