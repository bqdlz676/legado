package io.legado.app.ui.config.preview

import io.legado.app.core.host.searchfacet.FacetItem
import io.legado.app.core.host.searchfacet.FacetMark
import io.legado.app.core.host.searchfacet.FacetStage
import io.legado.app.core.host.searchfacet.SearchfacetHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分面统计预览桥单测：经 [FacetPreviewBridge] 对 core `searchfacet` Host 做断言。
 * 断言对象为三档桶标签 / 计数 / 整数百分比 / 四态 / 标记 / 统计计数；数值按 core 真实输出
 * 手算得出，改坏行为即变红，不做子串放宽。
 */
class FacetPreviewBridgeTest {

    private fun bridge() = FacetPreviewBridge()

    private fun item(
        id: String,
        source: String = "s1",
        category: String = "小说",
        year: Int? = 2020,
    ) = FacetItem(bookId = id, source = source, category = category, year = year)

    @Test
    fun `fresh bridge starts empty with zero stats`() {
        val view = bridge().snapshot()
        assertEquals(FacetStage.Empty, view.stage)
        assertEquals(0, view.total)
        assertTrue(view.sources.isEmpty())
        assertTrue(view.categories.isEmpty())
        assertTrue(view.years.isEmpty())
        assertNull(view.reason)
        assertEquals(0, view.stats.items)
        assertEquals(0, view.stats.invalid)
    }

    @Test
    fun `source buckets count and percent round`() {
        val view = bridge().submit(
            listOf(
                item("a", "s1"),
                item("b", "s1"),
                item("c", "s2"),
            ),
        )
        assertEquals(3, view.total)
        assertEquals("s1", view.sources[0].label)
        assertEquals(2, view.sources[0].count)
        assertEquals(67, view.sources[0].percent)
        assertEquals("s2", view.sources[1].label)
        assertEquals(1, view.sources[1].count)
        assertEquals(33, view.sources[1].percent)
        assertEquals(FacetStage.Ready, view.stage)
    }

    @Test
    fun `category buckets sort by count desc`() {
        val view = bridge().submit(
            listOf(
                item("a", category = "散文"),
                item("b", category = "小说"),
                item("c", category = "小说"),
            ),
        )
        assertEquals("小说", view.categories[0].label)
        assertEquals(2, view.categories[0].count)
        assertEquals("散文", view.categories[1].label)
    }

    @Test
    fun `null year and blank labels fall into unknown bucket`() {
        val view = bridge().submit(
            listOf(
                item("a", year = null),
                item("b", year = 2019),
                item("c", year = 2019),
                item("d", source = " ", category = "", year = null),
            ),
        )
        assertEquals("2019", view.years[0].label)
        assertEquals(2, view.years[0].count)
        assertEquals(SearchfacetHost.UNKNOWN, view.years[1].label)
        assertEquals(2, view.years[1].count)
        assertEquals(SearchfacetHost.UNKNOWN, view.sources[view.sources.size - 1].label)
        assertEquals(SearchfacetHost.UNKNOWN, view.categories[view.categories.size - 1].label)
    }

    @Test
    fun `blank book id is filtered and degrades`() {
        val bridge = bridge()
        val view = bridge.submit(
            listOf(
                item("  "),
                item("a"),
            ),
        )
        assertEquals(FacetMark.Degraded, view.mark)
        assertEquals(FacetStage.Degraded, view.stage)
        assertEquals(1, view.total)
        assertEquals(1, view.stats.invalid)
    }

    @Test
    fun `all invalid items fail with reason`() {
        val bridge = bridge()
        val view = bridge.submit(listOf(item(""), item(" ")))
        assertEquals(FacetMark.Invalid, view.mark)
        assertEquals(FacetStage.Failed, view.stage)
        assertTrue(view.sources.isEmpty())
        assertTrue(view.reason != null)
    }

    @Test
    fun `empty submission lands empty stage`() {
        val view = bridge().submit(emptyList())
        assertEquals(FacetMark.EmptySource, view.mark)
        assertEquals(FacetStage.Empty, view.stage)
        assertEquals(0, view.total)
    }

    @Test
    fun `reset clears summary while stats persist`() {
        val bridge = bridge()
        bridge.submit(listOf(item("a")))
        val view = bridge.reset()
        assertEquals(FacetStage.Empty, view.stage)
        assertEquals(0, view.total)
        assertTrue(view.years.isEmpty())
        assertTrue(bridge.snapshot().stats.items >= 1)
    }

    @Test
    fun `parser drops malformed lines and treats non integer year as missing`() {
        val raw = "a,源A,小说,2020\nb,源B,散文,abc\n,源C,分类,2020\n"
        val items = FacetPreviewBridge.parseItems(raw)
        assertEquals(2, items.size)
        assertEquals("a", items[0].bookId)
        assertEquals(2020, items[0].year)
        assertEquals("b", items[1].bookId)
        assertNull(items[1].year)
    }
}
