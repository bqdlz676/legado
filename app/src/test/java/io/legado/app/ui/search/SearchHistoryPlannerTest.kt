package io.legado.app.ui.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB279 · 搜索历史容量与重复置顶判定单测（纯 JVM，只用 org.junit，不触 Android / Compose 运行时）。
 *
 * 覆盖口径：四类拒绝态（空白 / 短词 / 上限非法 / 超长）、重复前移置顶、全半角与大小写归一并桶、
 * 容量淘汰最旧并回报淘汰项、上限内不淘汰、拒绝态快照回读、前缀相同不归并、混写折半角确定性、
 * 同输入重放逐字段一致。
 */
class SearchHistoryPlannerTest {

    private fun plan(
        history: List<String>,
        keyword: String,
        limit: Int = SearchHistoryLimits.DEFAULT_MAX_ENTRIES,
    ): SearchHistoryState = SearchHistoryPlanner.plan(history, keyword, limit)

    // ---- 拒绝态：空白 ----

    @Test
    fun `empty keyword rejected as blank`() {
        val state = plan(history = listOf("苹果"), keyword = "")
        assertTrue(state is SearchHistoryState.Rejected)
        assertEquals(SearchHistoryRejectReason.BLANK_KEYWORD, (state as SearchHistoryState.Rejected).reason)
        assertEquals(listOf("苹果"), state.entries)
    }

    @Test
    fun `spaces only keyword rejected as blank`() {
        val state = plan(history = emptyList(), keyword = "   ")
        assertEquals(SearchHistoryReasonCode.REJECTED, state.reasonCode)
        assertEquals(SearchHistoryRejectReason.BLANK_KEYWORD, (state as SearchHistoryState.Rejected).reason)
        assertTrue(state.entries.isEmpty())
    }

    @Test
    fun `full width spaces only rejected as blank`() {
        val state = plan(history = listOf("香蕉"), keyword = "　　")
        val rejected = state as SearchHistoryState.Rejected
        assertEquals(SearchHistoryRejectReason.BLANK_KEYWORD, rejected.reason)
        assertEquals(listOf("香蕉"), rejected.entries)
    }

    // ---- 拒绝态：短词 ----

    @Test
    fun `single latin char rejected as too short`() {
        val state = plan(history = emptyList(), keyword = "a")
        val rejected = state as SearchHistoryState.Rejected
        assertEquals(SearchHistoryRejectReason.KEYWORD_TOO_SHORT, rejected.reason)
        assertTrue(rejected.entries.isEmpty())
    }

    @Test
    fun `single cjk char rejected as too short`() {
        val state = plan(history = listOf("三国"), keyword = "书")
        val rejected = state as SearchHistoryState.Rejected
        assertEquals(SearchHistoryRejectReason.KEYWORD_TOO_SHORT, rejected.reason)
        assertEquals(listOf("三国"), rejected.entries)
    }

    // ---- 拒绝态：上限非法 ----

    @Test
    fun `zero limit rejected as illegal limit`() {
        val state = plan(history = listOf("苹果"), keyword = "香蕉", limit = 0)
        val rejected = state as SearchHistoryState.Rejected
        assertEquals(SearchHistoryRejectReason.ILLEGAL_LIMIT, rejected.reason)
        assertEquals(listOf("苹果"), rejected.entries)
    }

    @Test
    fun `negative limit rejected as illegal limit`() {
        val state = plan(history = emptyList(), keyword = "香蕉", limit = -3)
        val rejected = state as SearchHistoryState.Rejected
        assertEquals(SearchHistoryRejectReason.ILLEGAL_LIMIT, rejected.reason)
        assertTrue(rejected.entries.isEmpty())
    }

    @Test
    fun `illegal limit checked before keyword shape`() {
        val state = plan(history = listOf("苹果"), keyword = "", limit = 0)
        val rejected = state as SearchHistoryState.Rejected
        assertEquals(SearchHistoryRejectReason.ILLEGAL_LIMIT, rejected.reason)
        assertFalse(rejected.reason == SearchHistoryRejectReason.BLANK_KEYWORD)
    }

    // ---- 拒绝态：超长 ----

    @Test
    fun `overflow keyword rejected`() {
        val overflow = "a".repeat(SearchHistoryLimits.MAX_KEYWORD_LENGTH + 1)
        val state = plan(history = emptyList(), keyword = overflow)
        val rejected = state as SearchHistoryState.Rejected
        assertEquals(SearchHistoryRejectReason.KEYWORD_OVERFLOW, rejected.reason)
        assertTrue(rejected.entries.isEmpty())
    }

    // ---- 主路径：首条记录 ----

    @Test
    fun `first record on empty history`() {
        val state = plan(history = emptyList(), keyword = "三国演义")
        val recorded = state as SearchHistoryState.Recorded
        assertEquals(listOf("三国演义"), recorded.entries)
    }

    @Test
    fun `new keyword prepended to top`() {
        val state = plan(history = listOf("苹果", "香蕉"), keyword = "三国演义")
        val recorded = state as SearchHistoryState.Recorded
        assertEquals(listOf("三国演义", "苹果", "香蕉"), recorded.entries)
    }

    // ---- 重复项：置顶去重 ----

    @Test
    fun `duplicate moved to top without second slot`() {
        val state = plan(history = listOf("苹果", "香蕉"), keyword = "香蕉")
        val recorded = state as SearchHistoryState.Recorded
        assertEquals(listOf("香蕉", "苹果"), recorded.entries)
        assertEquals(2, recorded.entries.size)
    }

    @Test
    fun `full width folded duplicate merged`() {
        val state = plan(history = listOf("abc"), keyword = "ａｂｃ")
        val recorded = state as SearchHistoryState.Recorded
        assertEquals(listOf("abc"), recorded.entries)
        assertEquals(1, recorded.entries.size)
    }

    @Test
    fun `case insensitive duplicate merged`() {
        val state = plan(history = listOf("Abc"), keyword = "abc")
        val recorded = state as SearchHistoryState.Recorded
        assertEquals(listOf("abc"), recorded.entries)
    }

    // ---- 容量淘汰 ----

    @Test
    fun `evict oldest tail entry at capacity`() {
        // 单字词按 MIN_KEYWORD_LENGTH 不入历史，夹具取 ≥2 字符词，避免误触短词拒绝闸。
        val state = plan(history = listOf("ab", "cd"), keyword = "ef", limit = 2)
        val truncated = state as SearchHistoryState.Truncated
        assertEquals(listOf("ef", "ab"), truncated.entries)
        assertEquals(listOf("cd"), truncated.evictedKeys)
    }

    @Test
    fun `evicted keys reported in eviction order`() {
        val state = plan(history = listOf("ab", "cd", "ef"), keyword = "gh", limit = 2)
        val truncated = state as SearchHistoryState.Truncated
        assertEquals(listOf("gh", "ab"), truncated.entries)
        assertEquals(listOf("cd", "ef"), truncated.evictedKeys)
    }

    @Test
    fun `no eviction within limit`() {
        val state = plan(history = listOf("ab", "cd"), keyword = "ef", limit = 5)
        assertTrue(state is SearchHistoryState.Recorded)
        assertFalse(state is SearchHistoryState.Truncated)
        assertEquals(listOf("ef", "ab", "cd"), state.entries)
    }

    // ---- 拒绝态快照回读 ----

    @Test
    fun `rejected state keeps previous snapshot`() {
        val previous = listOf("苹果", "香蕉")
        val state = plan(history = previous, keyword = "   ")
        val rejected = state as SearchHistoryState.Rejected
        assertEquals(previous, rejected.previous.entries)
        assertEquals(previous, rejected.entries)
    }

    // ---- 不归并口径：前缀相同 ----

    @Test
    fun `prefix same entries are not merged`() {
        val state = plan(history = listOf("三国"), keyword = "三国演义")
        val recorded = state as SearchHistoryState.Recorded
        assertEquals(listOf("三国演义", "三国"), recorded.entries)
        assertEquals(2, recorded.entries.size)
    }

    // ---- 全半角混写确定性 ----

    @Test
    fun `mixed full half width folded deterministically`() {
        val state = plan(history = emptyList(), keyword = "Ａb １")
        val recorded = state as SearchHistoryState.Recorded
        assertEquals("ab 1", recorded.entries.first())
    }

    @Test
    fun `replay same input yields identical result`() {
        val first = plan(history = listOf("苹果", "香蕉"), keyword = "香蕉")
        val second = plan(history = listOf("苹果", "香蕉"), keyword = "香蕉")
        assertEquals(first.reasonCode, second.reasonCode)
        assertEquals(first.entries, second.entries)
    }
}
