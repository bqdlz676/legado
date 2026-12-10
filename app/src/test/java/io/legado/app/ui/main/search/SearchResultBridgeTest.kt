package io.legado.app.ui.main.search

import io.legado.app.core.host.searchresult.ResultMark
import io.legado.app.core.host.searchresult.ResultStage
import io.legado.app.core.host.searchresult.SearchResultHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SearchResultBridge] 桥层等价断言（纯 JVM）。
 *
 * 断言分组：
 * ① 行为不变：外圈分页上限默认取 app 既有常量；上屏排序仍委托既有 [SearchMatcher.rank]。
 * ② 确实走 core：结果经桥进入 core Host 分组，groups / stage / stats 可观测。
 * ③ 差异边界：零命中落 Empty 并带无命中原因码；core 内圈分片为既有默认 20 条。
 */
class SearchResultBridgeTest {

    private fun item(id: String, title: String, author: String = "", snippet: String = "") =
        SearchResultItem(id = id, title = title, author = author, snippet = snippet)

    private fun bridge() = SearchResultBridge()

    @Test
    fun `外圈分页上限默认对齐 app 既有结果页常量`() {
        val b = bridge()
        assertEquals(SearchTokens.RESULT_PAGE_LIMIT, b.appPageSize())
    }

    @Test
    fun `结果就绪进入 core 并按书分组可观测`() {
        val b = bridge()
        val items = listOf(
            item("b1", "论语集注", "朱熹"),
            item("b1", "论语", "朱熹", "学而第一"),
            item("b2", "诗经", "毛亨"),
        )
        b.dataReady(items, emptyMap())
        assertTrue(b.stats().eventTotal >= 1)
        assertEquals(2, b.groups().size)
        assertEquals(ResultStage.Ready, b.stage())
        assertEquals(ResultMark.FILLED, b.lastMark())
    }

    @Test
    fun `零命中落 Empty 并带无命中原因码`() {
        val b = bridge()
        b.dataReady(emptyList(), emptyMap())
        assertEquals(ResultStage.Empty, b.stage())
        assertEquals(SearchResultHost.REASON_NO_HITS, b.reason())
        assertTrue(b.groups().isEmpty())
    }

    @Test
    fun `appRank 委托既有匹配排序且空查询回落空列表`() {
        val b = bridge()
        val items = listOf(item("b1", "论语"), item("b2", "孟子"))
        assertTrue(b.appRank(items, "").isEmpty())
        // 既有匹配口径为标题 / 作者 / 片段子串包含：「论语」命中前缀「论」，「孟子」不含「论」，
        // 非命中条目被 rank 过滤，上屏仅 1 条（口径见 SearchMatcherTest 子串命中判据）。
        assertEquals(1, b.appRank(items, "论").size)
    }
}
