package io.legado.app.core.host.searchfacet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** searchfacet 三档分面统计纯 JVM 单测；纯函数入参，断言均为具体值。 */
class SearchfacetHostTest {

    private fun item(
        id: String,
        source: String = "s1",
        category: String = "小说",
        year: Int? = 2020,
    ) = FacetItem(bookId = id, source = source, category = category, year = year)

    private fun seededHost(items: List<FacetItem>): SearchfacetHost {
        val host = SearchfacetHost()
        host.accept(FacetEvent.DataReady(items))
        return host
    }

    @Test
    fun `source buckets count and percent round`() {
        val host = seededHost(
            listOf(item("a", "s1"), item("b", "s1"), item("c", "s2")),
        )
        val summary = host.accept(FacetEvent.Compile).summary
        assertEquals(3, summary.total)
        assertEquals("s1", summary.sources[0].label)
        assertEquals(2, summary.sources[0].count)
        assertEquals(67, summary.sources[0].percent)
        assertEquals("s2", summary.sources[1].label)
        assertEquals(1, summary.sources[1].count)
        assertEquals(33, summary.sources[1].percent)
    }

    @Test
    fun `category buckets sort by count desc`() {
        val summary = seededHost(
            listOf(
                item("a", category = "散文"),
                item("b", category = "小说"),
                item("c", category = "小说"),
            ),
        ).accept(FacetEvent.Compile).summary
        assertEquals("小说", summary.categories[0].label)
        assertEquals(2, summary.categories[0].count)
        assertEquals("散文", summary.categories[1].label)
    }

    @Test
    fun `null year falls into unknown bucket`() {
        val summary = seededHost(
            listOf(item("a", year = null), item("b", year = 2019), item("c", year = 2019)),
        ).accept(FacetEvent.Compile).summary
        assertEquals("2019", summary.years[0].label)
        assertEquals(2, summary.years[0].count)
        assertEquals(SearchfacetHost.UNKNOWN, summary.years[1].label)
        assertEquals(1, summary.years[1].count)
    }

    @Test
    fun `blank source and category fall into unknown bucket`() {
        val summary = seededHost(
            listOf(item("a", source = " ", category = "")),
        ).accept(FacetEvent.Compile).summary
        assertEquals(SearchfacetHost.UNKNOWN, summary.sources[0].label)
        assertEquals(SearchfacetHost.UNKNOWN, summary.categories[0].label)
    }

    @Test
    fun `percent rounds half up`() {
        val summary = seededHost(
            listOf(
                item("a", year = 1),
                item("b", year = 2),
                item("c", year = 3),
                item("d", year = 4),
                item("e", year = 5),
                item("f", year = 6),
                item("g", year = 7),
                item("h", year = 8),
            ),
        ).accept(FacetEvent.Compile).summary
        val one = summary.years.first { it.count == 1 }
        assertEquals(13, one.percent)
    }

    @Test
    fun `empty source goes to empty stage`() {
        val host = seededHost(emptyList())
        val result = host.accept(FacetEvent.Compile)
        assertEquals(FacetMark.EmptySource, result.mark)
        assertEquals(FacetStage.Empty, host.stage())
        assertEquals(0, result.summary.total)
    }

    @Test
    fun `blank book id is filtered and degrades`() {
        val host = seededHost(
            listOf(item("  "), item("a")),
        )
        val result = host.accept(FacetEvent.Compile)
        assertEquals(FacetMark.Degraded, result.mark)
        assertEquals(FacetStage.Degraded, host.stage())
        assertEquals(1, result.summary.total)
    }

    @Test
    fun `all invalid items fail`() {
        val host = seededHost(listOf(item(""), item(" ")))
        val result = host.accept(FacetEvent.Compile)
        assertEquals(FacetMark.Invalid, result.mark)
        assertEquals(FacetStage.Failed, host.stage())
        assertTrue(result.summary.sources.isEmpty())
    }

    @Test
    fun `reset clears summary`() {
        val host = seededHost(listOf(item("a")))
        host.accept(FacetEvent.Compile)
        host.accept(FacetEvent.Reset)
        assertEquals(0, host.summary().total)
        assertTrue(host.summary().years.isEmpty())
        assertEquals(FacetStage.Empty, host.stage())
    }

    @Test
    fun `stats bucket counts`() {
        val host = seededHost(
            listOf(item("a", source = "s1"), item("b", source = "s2"), item(" ")),
        )
        host.accept(FacetEvent.Compile)
        val s = host.stats().snapshot()
        assertEquals(2, s["items"])
        assertEquals(2, s["sources"])
        // 三条 category 均为默认「小说」，归一后同一类，categories 为 1。
        assertEquals(1, s["categories"])
        assertEquals(1, s["invalid"])
    }

    @Test
    fun `bucket tie broken by label asc`() {
        val summary = seededHost(
            listOf(item("a", category = "乙"), item("b", category = "甲")),
        ).accept(FacetEvent.Compile).summary
        // count 并列按 label 码点升序：乙 U+4E59 < 甲 U+7532，故 [乙, 甲]。
        assertEquals("乙", summary.categories[0].label)
        assertEquals("甲", summary.categories[1].label)
    }

    @Test
    fun `snapshot summary is immutable after new data`() {
        val host = seededHost(listOf(item("a", year = 2001)))
        host.accept(FacetEvent.Compile)
        val snap = host.summary()
        host.accept(FacetEvent.DataReady(listOf(item("z", year = 2022))))
        host.accept(FacetEvent.Compile)
        assertEquals(1, snap.total)
        assertEquals(2001, snap.years[0].label.toInt())
        assertEquals(2022, host.summary().years[0].label.toInt())
    }

    // 主路径：facet 纯函数直调，三条有效条目汇总 total 为 3。
    @Test
    fun `facet pure function reports total`() {
        val host = SearchfacetHost()
        val summary = host.facet(listOf(item("a"), item("b"), item("c")))
        assertEquals(3, summary.total)
    }

    // 边界：四份里两份占 50%，一份占 25%，四舍五入到整。
    @Test
    fun `percent half and quarter round to integer`() {
        val host = SearchfacetHost()
        val summary = host.facet(
            listOf(
                item("a", year = 1),
                item("b", year = 1),
                item("c", year = 2),
                item("d", year = 3),
            ),
        )
        assertEquals(50, summary.years.first { it.label == "1" }.percent)
        assertEquals(25, summary.years.first { it.label == "2" }.percent)
    }
}
