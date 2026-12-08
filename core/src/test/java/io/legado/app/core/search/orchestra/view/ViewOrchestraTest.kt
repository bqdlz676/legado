package io.legado.app.core.search.orchestra.view

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** view 子包单测：片段边界、重叠高亮合并、分页末页、空态封闭（纯 JVM，只用 org.junit）。 */
class ViewOrchestraTest {

    // ---- HitSnippet ----

    @Test
    fun `片段以命中词为中心取上下文并保留本地命中区间`() {
        val text = "foo bar baz qux"
        val snippet = HitSnippet.cut(text, hitStart = 8, hitLength = 3, radius = 2)

        assertEquals("bar baz qux", snippet.text) // 刀口在空格词界处收住
        assertEquals(4, snippet.hitStart) // baz 在片段内 4 起始
        assertEquals(7, snippet.hitEnd)
        assertEquals(true, snippet.trimmedLeft) // 左侧真切掉了前文
        assertEquals(false, snippet.trimmedRight) // 贴段尾，右侧未裁
    }

    @Test
    fun `空正文返回空片段`() {
        val snippet = HitSnippet.cut("", hitStart = 0, hitLength = 1, radius = 3)

        assertEquals("", snippet.text)
        assertEquals(0, snippet.hitStart)
        assertEquals(0, snippet.hitEnd)
        assertEquals(false, snippet.trimmedLeft)
        assertEquals(false, snippet.trimmedRight)
    }

    @Test
    fun `命中下标越界钳进正文边界`() {
        val snippet = HitSnippet.cut("甲乙丙", hitStart = 99, hitLength = 1, radius = 1)

        assertEquals("甲乙丙", snippet.text)
        assertTrue(snippet.hitStart >= 0)
        assertTrue(snippet.hitEnd <= snippet.text.length)
    }

    @Test
    fun `刀口不截断词且命中词完整留在片段内`() {
        val text = "前言带过，中宫深处，末段收束"
        val snippet = HitSnippet.cut(text, hitStart = 5, hitLength = 2, radius = 2)

        assertTrue(snippet.text.contains("中宫")) // 命中词完整
        assertFalse(snippet.text.startsWith("，")) // 片段不以标点起头
        assertFalse(snippet.text.endsWith("，")) // 片段不以标点收尾
    }

    // ---- HitHighlight ----

    @Test
    fun `重叠高亮区间合并为一个`() {
        val merged = HitHighlight.merge(listOf(Highlight(0, 3), Highlight(2, 5)), textLength = 10)

        assertEquals(1, merged.size)
        assertEquals(0, merged[0].start)
        assertEquals(5, merged[0].end)
    }

    @Test
    fun `首尾相接但不相交的区间保留分开`() {
        val merged = HitHighlight.merge(listOf(Highlight(0, 2), Highlight(2, 4)), textLength = 10)

        assertEquals(2, merged.size)
        assertEquals(0, merged[0].start)
        assertEquals(4, merged[1].end)
    }

    @Test
    fun `非法区间丢弃且越界区间钳进长度`() {
        val merged = HitHighlight.merge(
            listOf(Highlight(3, 2), Highlight(-1, 5), Highlight(2, 9)),
            textLength = 5,
        )

        assertEquals(1, merged.size) // [3,2) 非法丢弃；[-1,5)→[0,5)；[2,9)→[2,5) 与之重叠并入
        assertEquals(0, merged[0].start)
        assertEquals(5, merged[0].end)
    }

    // ---- HitPage ----

    @Test
    fun `分页算总页数且末页不足一页照出`() {
        val items = (1..10).toList()
        val first = HitPage.paginate(items, pageIndex = 0, pageSize = 3)
        val last = HitPage.paginate(items, pageIndex = 3, pageSize = 3)

        assertEquals(4, first.totalPages) // ceil(10/3)
        assertEquals(3, first.items.size)
        assertEquals(true, first.hasMore)
        assertEquals(1, last.items.size) // 末页只余 1 条，不补空
        assertEquals(false, last.hasMore)
        assertEquals(10, last.total)
    }

    @Test
    fun `页宽非正兜底为 1`() {
        val page = HitPage.paginate((1..5).toList(), pageIndex = 2, pageSize = 0)

        assertEquals(1, page.pageSize)
        assertEquals(5, page.totalPages)
        assertEquals(3, page.items.single())
    }

    @Test
    fun `空列表分页总页数为 0 且无后续页`() {
        val page = HitPage.paginate(emptyList<Int>(), pageIndex = 0, pageSize = 3)

        assertEquals(0, page.totalPages)
        assertEquals(0, page.items.size)
        assertEquals(false, page.hasMore)
    }

    // ---- HitEmpty ----

    @Test
    fun `未命中空态建议词剔除原查询并保序去重`() {
        val state = HitEmpty.noMatch(
            query = "红楼",
            history = listOf("红楼", "水浒", "水浒", "西游"),
            popular = listOf("西游", "三国"),
        )

        assertEquals(EmptyReason.NO_MATCH, state.reason)
        assertEquals(true, state.retryable)
        assertEquals(listOf("水浒", "西游", "三国"), state.suggestions) // 原查询剔除、重复去重
        assertTrue(state.suggestions.isNotEmpty()) // 禁空列表裸奔
    }

    @Test
    fun `两路建议皆空时回兜底建议`() {
        val state = HitEmpty.noMatch("冷门词", emptyList(), emptyList())

        assertTrue(state.suggestions.isNotEmpty())
        assertTrue(state.suggestions.all { it.isNotBlank() })
    }

    @Test
    fun `空查询态不可重试`() {
        val state = HitEmpty.emptyQuery()

        assertEquals(EmptyReason.EMPTY_QUERY, state.reason)
        assertEquals(false, state.retryable)
        assertTrue(state.suggestions.isNotEmpty())
    }
}
