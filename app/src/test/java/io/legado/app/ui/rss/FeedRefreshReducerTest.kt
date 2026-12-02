package io.legado.app.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FeedRefreshReducer] 与 [FeedRefreshState] 纯状态机单测。
 *
 * 覆盖：首屏成功、下拉刷新新增、无新增、离线保留列表、鉴权失败、网络失败、旧回包丢弃、
 * 重复刷新幂等、空订阅源、超量回包截断、恢复联网后重拉；每个 sealed 分支与每条失败码至少一条断言。
 * 本件不跑编译，红绿只认云端 CI；断言均为可失败断言，禁 `assertTrue(true)` 式空转。
 */
class FeedRefreshReducerTest {

    private fun entry(id: String, title: String = "标题-$id") = FeedEntry(id = id, title = title)

    private fun ready(seq: Long, entries: List<FeedEntry>, newCount: Int, at: Long = 1000L) =
        FeedRefreshEvent.EntriesReady(seq, entries, newCount, at)

    @Test
    fun `first screen success carries new count and success time`() {
        val loading = FeedRefreshReducer.reduce(
            FeedRefreshState.Idle,
            FeedRefreshEvent.StartFirstScreen(requestSeq = 1, sourceCount = 2),
        )
        assertTrue(loading is FeedRefreshState.FirstScreenLoading)

        val after = FeedRefreshReducer.reduce(
            loading,
            ready(1, listOf(entry("a"), entry("b"), entry("c")), newCount = 3),
        )
        val ok = after as FeedRefreshState.Success
        assertEquals(3, ok.newCount)
        assertEquals(3, ok.entries.size)
        assertEquals(1000L, ok.lastSuccessAt)
        assertFalse(ok.capped)
    }

    @Test
    fun `pull refresh success adds new entries`() {
        val seeded = FeedRefreshState.Success(
            entries = listOf(entry("a")),
            newCount = 1,
            capped = false,
            lastSuccessAt = 1000L,
        )
        val refreshing = FeedRefreshReducer.reduce(seeded, FeedRefreshEvent.StartPullRefresh(2))
        val inFlight = refreshing as FeedRefreshState.Refreshing
        assertEquals(1, inFlight.entries.size)
        assertEquals(1000L, inFlight.lastSuccessAt)

        val after = FeedRefreshReducer.reduce(
            inFlight,
            ready(2, listOf(entry("a"), entry("b")), newCount = 1, at = 2000L),
        )
        val ok = after as FeedRefreshState.Success
        assertEquals(1, ok.newCount)
        assertEquals(2, ok.entries.size)
        assertEquals(2000L, ok.lastSuccessAt)
    }

    @Test
    fun `refresh with zero new enters no new keeping list`() {
        val seeded = FeedRefreshState.Success(
            entries = listOf(entry("a")),
            newCount = 1,
            capped = false,
            lastSuccessAt = 1000L,
        )
        val refreshing = FeedRefreshReducer.reduce(seeded, FeedRefreshEvent.StartPullRefresh(2))

        val noNew = FeedRefreshReducer.reduce(
            refreshing,
            ready(2, listOf(entry("a")), newCount = 0, at = 2000L),
        )
        val nn = noNew as FeedRefreshState.NoNew
        assertEquals(1, nn.entries.size)
        assertEquals(1000L, nn.lastSuccessAt)
    }

    @Test
    fun `offline keeps loaded entries and last success time`() {
        val seeded = FeedRefreshState.Success(
            entries = listOf(entry("a"), entry("b")),
            newCount = 2,
            capped = false,
            lastSuccessAt = 1000L,
        )

        val offline = FeedRefreshReducer.reduce(seeded, FeedRefreshEvent.Offline("断网"))
        val off = offline as FeedRefreshState.Offline
        assertEquals(2, off.entries.size)
        assertEquals(1000L, off.lastSuccessAt)
        assertEquals("断网", off.reason)
    }

    @Test
    fun `auth failed state splits from network failure`() {
        val seeded = FeedRefreshState.Success(
            entries = listOf(entry("a")),
            newCount = 1,
            capped = false,
            lastSuccessAt = 1000L,
        )
        val refreshing = FeedRefreshReducer.reduce(seeded, FeedRefreshEvent.StartPullRefresh(2))

        val auth = FeedRefreshReducer.reduce(refreshing, FeedRefreshEvent.AuthFailed(2, "401 未授权"))
        val authState = auth as FeedRefreshState.AuthFailed
        assertEquals(1, authState.entries.size)
        assertEquals(1000L, authState.lastSuccessAt)
        assertEquals("401 未授权", authState.reason)

        val refreshing2 = FeedRefreshReducer.reduce(seeded, FeedRefreshEvent.StartPullRefresh(3))
        val net = FeedRefreshReducer.reduce(
            refreshing2,
            FeedRefreshEvent.FetchFailed(3, FeedFailureCode.NETWORK, "连接被拒"),
        )
        val netState = net as FeedRefreshState.Failed
        assertEquals(FeedFailureCode.NETWORK, netState.failureCode)
    }

    @Test
    fun `network failure keeps loaded list and previous success time`() {
        val seeded = FeedRefreshState.Success(
            entries = listOf(entry("a"), entry("b")),
            newCount = 2,
            capped = false,
            lastSuccessAt = 1000L,
        )
        val refreshing = FeedRefreshReducer.reduce(seeded, FeedRefreshEvent.StartPullRefresh(2))

        val failed = FeedRefreshReducer.reduce(
            refreshing,
            FeedRefreshEvent.FetchFailed(2, FeedFailureCode.NETWORK, "连接被拒"),
        )
        val f = failed as FeedRefreshState.Failed
        assertEquals(2, f.entries.size)
        assertEquals(1000L, f.lastSuccessAt)
        assertEquals(FeedFailureCode.NETWORK, f.failureCode)
    }

    @Test
    fun `stale success packet is discarded`() {
        val loading = FeedRefreshState.FirstScreenLoading(1)

        val stale = FeedRefreshReducer.reduce(
            loading,
            ready(2, listOf(entry("a")), newCount = 1),
        )
        assertTrue(stale is FeedRefreshState.FirstScreenLoading)
    }

    @Test
    fun `concurrent pull refresh is idempotent`() {
        val seeded = FeedRefreshState.Success(
            entries = listOf(entry("a")),
            newCount = 1,
            capped = false,
            lastSuccessAt = 1000L,
        )
        val first = FeedRefreshReducer.reduce(seeded, FeedRefreshEvent.StartPullRefresh(2))
        val second = FeedRefreshReducer.reduce(first, FeedRefreshEvent.StartPullRefresh(3))

        val inFlight = second as FeedRefreshState.Refreshing
        assertEquals(2, inFlight.requestSeq)
        assertEquals(1, inFlight.entries.size)
    }

    @Test
    fun `empty source rejected as no sources without request`() {
        val noSources = FeedRefreshReducer.reduce(
            FeedRefreshState.Idle,
            FeedRefreshEvent.StartFirstScreen(requestSeq = 1, sourceCount = 0),
        )
        assertTrue(noSources is FeedRefreshState.NoSources)
        assertTrue(noSources.entries.isEmpty())
        assertNull(noSources.lastSuccessAt)
    }

    @Test
    fun `overfull packet truncated to limit with capped flag`() {
        val loading = FeedRefreshState.FirstScreenLoading(1)
        val big = (1..60).map { entry("id-$it") }

        val after = FeedRefreshReducer.reduce(loading, ready(1, big, newCount = 60))
        val ok = after as FeedRefreshState.Success
        assertEquals(FeedRefreshLimits.MAX_FEED_ITEMS, ok.entries.size)
        assertTrue(ok.capped)
        assertEquals(60, ok.newCount)
    }

    @Test
    fun `reconnect after offline refetches and succeeds`() {
        val offline = FeedRefreshState.Offline(
            entries = listOf(entry("a")),
            lastSuccessAt = 1000L,
            reason = "断网",
        )
        val refreshing = FeedRefreshReducer.reduce(offline, FeedRefreshEvent.StartPullRefresh(4))
        assertTrue(refreshing is FeedRefreshState.Refreshing)

        val after = FeedRefreshReducer.reduce(
            refreshing,
            ready(4, listOf(entry("a"), entry("b")), newCount = 1, at = 2000L),
        )
        val ok = after as FeedRefreshState.Success
        assertEquals(1, ok.newCount)
        assertEquals(2000L, ok.lastSuccessAt)
    }

    @Test
    fun `first screen failure keeps empty list and null success time`() {
        val loading = FeedRefreshState.FirstScreenLoading(1)

        val failed = FeedRefreshReducer.reduce(
            loading,
            FeedRefreshEvent.FetchFailed(1, FeedFailureCode.SOURCE_ERROR, "解析失败"),
        )
        val f = failed as FeedRefreshState.Failed
        assertTrue(f.entries.isEmpty())
        assertNull(f.lastSuccessAt)
        assertEquals(FeedFailureCode.SOURCE_ERROR, f.failureCode)
    }

    @Test
    fun `stale failure packet discarded`() {
        val loading = FeedRefreshState.FirstScreenLoading(1)

        val stale = FeedRefreshReducer.reduce(
            loading,
            FeedRefreshEvent.FetchFailed(2, FeedFailureCode.NETWORK, "旧失败"),
        )
        assertTrue(stale is FeedRefreshState.FirstScreenLoading)
    }

    @Test
    fun `stale auth packet discarded`() {
        val loading = FeedRefreshState.FirstScreenLoading(1)

        val stale = FeedRefreshReducer.reduce(
            loading,
            FeedRefreshEvent.AuthFailed(2, "旧鉴权拒绝"),
        )
        assertTrue(stale is FeedRefreshState.FirstScreenLoading)
    }

    @Test
    fun `timeout failure code retained on failure state`() {
        val loading = FeedRefreshState.FirstScreenLoading(1)

        val failed = FeedRefreshReducer.reduce(
            loading,
            FeedRefreshEvent.FetchFailed(1, FeedFailureCode.TIMEOUT, "响应超时"),
        )
        assertEquals(FeedFailureCode.TIMEOUT, (failed as FeedRefreshState.Failed).failureCode)
    }

    @Test
    fun `reset returns to idle`() {
        val seeded = FeedRefreshState.Success(
            entries = listOf(entry("a")),
            newCount = 1,
            capped = false,
            lastSuccessAt = 1000L,
        )

        val reset = FeedRefreshReducer.reduce(seeded, FeedRefreshEvent.Reset)
        assertEquals(FeedRefreshState.Idle, reset)
        assertTrue(reset.entries.isEmpty())
        assertNull(reset.lastSuccessAt)
    }

    @Test
    fun `in flight first screen ignores duplicate start`() {
        val loading = FeedRefreshState.FirstScreenLoading(1)

        val again = FeedRefreshReducer.reduce(
            loading,
            FeedRefreshEvent.StartFirstScreen(requestSeq = 2, sourceCount = 3),
        )
        val inFlight = again as FeedRefreshState.FirstScreenLoading
        assertEquals(1, inFlight.requestSeq)
    }

    @Test
    fun `no new keeps previous last success time`() {
        val seeded = FeedRefreshState.Success(
            entries = listOf(entry("a")),
            newCount = 1,
            capped = false,
            lastSuccessAt = 900L,
        )
        val refreshing = FeedRefreshReducer.reduce(seeded, FeedRefreshEvent.StartPullRefresh(2))

        val noNew = FeedRefreshReducer.reduce(
            refreshing,
            ready(2, listOf(entry("a")), newCount = 0, at = 1800L),
        )
        assertEquals(900L, (noNew as FeedRefreshState.NoNew).lastSuccessAt)
    }

    @Test
    fun `offline after failed first screen keeps null success time`() {
        val failed = FeedRefreshState.Failed(
            failureCode = FeedFailureCode.OTHER,
            reason = "其他失败",
            entries = emptyList(),
            lastSuccessAt = null,
        )

        val offline = FeedRefreshReducer.reduce(failed, FeedRefreshEvent.Offline("断网"))
        assertNull((offline as FeedRefreshState.Offline).lastSuccessAt)
        assertTrue(offline.entries.isEmpty())
    }

    @Test
    fun `auth failed keeps loaded entries`() {
        val seeded = FeedRefreshState.Success(
            entries = listOf(entry("a"), entry("b")),
            newCount = 2,
            capped = false,
            lastSuccessAt = 1000L,
        )
        val refreshing = FeedRefreshReducer.reduce(seeded, FeedRefreshEvent.StartPullRefresh(2))

        val auth = FeedRefreshReducer.reduce(refreshing, FeedRefreshEvent.AuthFailed(2, "需要重新登录"))
        val authState = auth as FeedRefreshState.AuthFailed
        assertEquals(2, authState.entries.size)
        assertEquals(1000L, authState.lastSuccessAt)
    }

    @Test
    fun `parse failure lands on parse failure code`() {
        val loading = FeedRefreshState.FirstScreenLoading(1)

        val failed = FeedRefreshReducer.reduce(
            loading,
            FeedRefreshEvent.FetchFailed(1, FeedFailureCode.PARSE, "规则失配"),
        )
        assertEquals(FeedFailureCode.PARSE, (failed as FeedRefreshState.Failed).failureCode)
    }
}
