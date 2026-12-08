package io.legado.app.core.host.discoverfeed

import io.legado.app.core.host.discoverfeed.CardKind
import io.legado.app.core.host.discoverfeed.DiscoverFeedHost
import io.legado.app.core.host.discoverfeed.DiscoverFeedStats
import io.legado.app.core.host.discoverfeed.FeedCard
import io.legado.app.core.host.discoverfeed.FeedEvent
import io.legado.app.core.host.discoverfeed.FeedHostState
import io.legado.app.core.host.discoverfeed.FeedMark
import io.legado.app.core.host.discoverfeed.FeedResult
import io.legado.app.core.host.discoverfeed.FeedState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * discoverfeed 发现页卡流状态机纯 JVM 单测。
 *
 * 判据回源派单 §4：去重保留首条、同类超限换位且确定、分页容量与翻页条件、
 * 高度预算截断不丢弃、DataMissing 保留已有卡、四态显式、复位。断言按列表 / 数值
 * 全等比对，改坏即红，不做子串放宽。
 */
class DiscoverFeedHostTest {

    private fun card(id: String, kind: CardKind, heightPx: Int = 100) =
        FeedCard(id, kind, heightPx)

    private fun snapshotOf(result: FeedResult): FeedState = when (result.state) {
        is FeedHostState.Ready -> result.state.snapshot
        is FeedHostState.Degraded -> result.state.snapshot
        is FeedHostState.Empty -> result.state.snapshot
        is FeedHostState.Failed -> result.state.snapshot
    }

    private fun hostWith(cards: List<FeedCard>): DiscoverFeedHost {
        val host = DiscoverFeedHost()
        host.accept(FeedEvent.DataReady(cards))
        return host
    }

    // §4 判据 1 · 同 id 只保留首次出现，计 deduped。
    @Test
    fun `dedup keeps first occurrence and counts deduped`() {
        val host = hostWith(
            listOf(
                card("a", CardKind.HISTORY),
                card("a", CardKind.RELIC),
                card("b", CardKind.QUOTE),
            ),
        )
        val snapshot = snapshotOf(host.accept(FeedEvent.PageLoaded(emptyList())))
        assertEquals(2, snapshot.cards.size)
        assertEquals("a", snapshot.cards.first().id)
        assertEquals(CardKind.HISTORY, snapshot.cards.first().kind)
        assertEquals(1, host.stats().deduped)
    }

    // §4 判据 2 · 同类三连与后续第一张异类卡换位；序列确定，断言换位后顺序。
    @Test
    fun `three consecutive same kind swap with first different`() {
        val host = hostWith(
            listOf(
                card("h1", CardKind.HISTORY),
                card("h2", CardKind.HISTORY),
                card("h3", CardKind.HISTORY),
                card("r1", CardKind.RELIC),
            ),
        )
        val snapshot = snapshotOf(host.accept(FeedEvent.PageLoaded(emptyList())))
        assertEquals(listOf("h1", "h2", "r1", "h3"), snapshot.cards.map { it.id })
        assertEquals(1, host.stats().reordered)
    }

    // §4 判据 2 · 同类跑到底、无异类可换：原样保留，不抛异常，不计换位。
    @Test
    fun `same kind run without different kind stays in place`() {
        val host = hostWith(
            listOf(
                card("h1", CardKind.HISTORY),
                card("h2", CardKind.HISTORY),
                card("h3", CardKind.HISTORY),
            ),
        )
        val snapshot = snapshotOf(host.accept(FeedEvent.PageLoaded(emptyList())))
        assertEquals(listOf("h1", "h2", "h3"), snapshot.cards.map { it.id })
        assertEquals(0, host.stats().reordered)
    }

    // §4 判据 3 · 无更多 / 加载中翻页被拒；翻页条件满足才置 loading。
    @Test
    fun `loadMore rejected when no more or loading`() {
        val exhausted = hostWith(listOf(card("a", CardKind.HISTORY)))
        val noMore = exhausted.accept(FeedEvent.LoadMore)
        assertEquals(FeedMark.REJECTED, noMore.mark)
        assertFalse(noMore.consumed)

        val paged = hostWith((1..16).map { card("c$it", CardKind.HISTORY) })
        val first = paged.accept(FeedEvent.LoadMore)
        assertTrue(first.consumed)
        assertTrue(snapshotOf(first).loading)
        val second = paged.accept(FeedEvent.LoadMore)
        assertEquals(FeedMark.REJECTED, second.mark)
        assertFalse(second.consumed)
    }

    // §4 判据 3 · PageLoaded 后 page+1；空页 hasMore=false，已有卡保留。
    @Test
    fun `pageLoaded increments page and empty page sets hasMore false`() {
        val host = hostWith((1..8).map { card("c$it", CardKind.HISTORY) })
        val loaded = host.accept(FeedEvent.PageLoaded(listOf(card("n1", CardKind.RELIC))))
        val snapshot = snapshotOf(loaded)
        assertEquals(2, snapshot.page)
        assertEquals(9, snapshot.cards.size)
        host.accept(FeedEvent.LoadMore)
        val empty = host.accept(FeedEvent.PageLoaded(emptyList()))
        assertFalse(snapshotOf(empty).hasMore)
        assertEquals(9, snapshotOf(empty).cards.size)
    }

    // §4 判据 4 · 超高度预算从尾部截断，计 clipped；被截卡留待下一页。
    @Test
    fun `height budget clips tail and counts clipped`() {
        val host = hostWith((1..8).map { card("c$it", CardKind.HISTORY, 600) })
        val snapshot = snapshotOf(host.accept(FeedEvent.LoadMore))
        assertEquals(6, snapshot.cards.size)
        assertEquals(1, host.stats().clipped)
        assertTrue(snapshot.hasMore)
    }

    // §4 判据 4 · 被截的卡不丢弃：下一页空回流时补回可见切片。
    @Test
    fun `clipped cards are not discarded and appear next page`() {
        val host = hostWith((1..8).map { card("c$it", CardKind.HISTORY, 600) })
        host.accept(FeedEvent.LoadMore)
        val next = host.accept(FeedEvent.PageLoaded(emptyList()))
        val snapshot = snapshotOf(next)
        assertEquals(8, snapshot.cards.size)
        assertEquals(
            listOf("c1", "c2", "c3", "c4", "c5", "c6", "c7", "c8"),
            snapshot.cards.map { it.id },
        )
    }

    // §4 判据 5 · DataMissing 保留已有卡、loading=false，进 Failed，不清空。
    @Test
    fun `data missing keeps existing cards and clears loading`() {
        val host = hostWith(
            listOf(card("a", CardKind.HISTORY), card("b", CardKind.RELIC)),
        )
        host.accept(FeedEvent.LoadMore)
        val missing = host.accept(FeedEvent.DataMissing("发现页离线，缓存为空"))
        assertTrue(missing.state is FeedHostState.Failed)
        val failed = missing.state as FeedHostState.Failed
        assertEquals("发现页离线，缓存为空", failed.reason)
        assertEquals(2, failed.snapshot.cards.size)
        assertFalse(failed.snapshot.loading)
    }

    // §4 判据 6 · 四态：Ready / Degraded / Empty / Failed 分流正确。
    @Test
    fun `states ready degraded empty failed`() {
        val clean = hostWith(listOf(card("a", CardKind.HISTORY)))
        assertTrue(clean.accept(FeedEvent.PageLoaded(emptyList())).state is FeedHostState.Ready)

        val degraded = hostWith(
            listOf(
                card("h1", CardKind.HISTORY),
                card("h2", CardKind.HISTORY),
                card("h3", CardKind.HISTORY),
                card("r1", CardKind.RELIC),
            ),
        )
        assertTrue(degraded.accept(FeedEvent.PageLoaded(emptyList())).state is FeedHostState.Degraded)

        val empty = DiscoverFeedHost()
        assertTrue(empty.accept(FeedEvent.DataReady(emptyList())).state is FeedHostState.Empty)

        val failed = DiscoverFeedHost()
        val missing = failed.accept(FeedEvent.DataMissing("离线"))
        assertTrue(missing.state is FeedHostState.Failed)
        assertEquals("离线", (missing.state as FeedHostState.Failed).reason)
    }

    // §4 判据 7 · Reset 回初始：page 0、hasMore true、cards 空。
    @Test
    fun `reset returns to initial page zero hasMore true empty cards`() {
        val host = hostWith((1..16).map { card("c$it", CardKind.HISTORY) })
        host.accept(FeedEvent.LoadMore)
        val reset = host.accept(FeedEvent.Reset)
        val snapshot = snapshotOf(reset)
        assertEquals(0, snapshot.page)
        assertTrue(snapshot.hasMore)
        assertTrue(snapshot.cards.isEmpty())
    }

    // §4 判据 3 · 每页容量 8：首屏最多 8 张，其余留待下一页。
    @Test
    fun `page size caps at eight per page`() {
        val host = hostWith((1..16).map { card("c$it", CardKind.HISTORY) })
        val snapshot = snapshotOf(host.accept(FeedEvent.PageLoaded(emptyList())))
        assertEquals(8, snapshot.cards.size)
        assertEquals(1, snapshot.page)
        assertTrue(snapshot.hasMore)
    }

    // 对账：事件总数如实累计；Empty 基线与实测快照不同对象，键名固定。
    @Test
    fun `stats snapshot and empty baseline`() {
        val host = hostWith(
            listOf(card("a", CardKind.HISTORY), card("a", CardKind.RELIC)),
        )
        host.accept(FeedEvent.LoadMore)
        val stats: DiscoverFeedStats = host.stats()
        // 仅 DataReady 与 LoadMore 两条事件投递（DiscoverFeedHost:85），events=2
        assertEquals(2, stats.events)
        assertEquals(1, stats.deduped)
        assertFalse(DiscoverFeedStats.Empty === stats)
        assertEquals(0, DiscoverFeedStats.Empty.snapshot()["reordered"])
        assertEquals(0, DiscoverFeedStats.Empty.snapshot()["clipped"])
    }

    @Test
    fun `events and rejected counters count concrete values`() {
        val host = hostWith(
            listOf(card("a", CardKind.HISTORY), card("a", CardKind.RELIC), card("b", CardKind.QUOTE)),
        )
        host.accept(FeedEvent.LoadMore)
        host.accept(FeedEvent.LoadMore)
        val stats = host.stats()
        assertEquals(3, stats.events)
        // 去重后仅 2 张、hasMore=false，两次 LoadMore 均被翻页条件拦截（DiscoverFeedHost:122-125），拒计 2
        assertEquals(2, stats.rejected)
        assertEquals(1, stats.deduped)
    }

    @Test
    fun `snapshot carries all five stat keys`() {
        val host = hostWith(
            listOf(card("a", CardKind.HISTORY), card("b", CardKind.RELIC)),
        )
        val snap = host.stats().snapshot()
        assertEquals(
            setOf("events", "rejected", "deduped", "reordered", "clipped"),
            snap.keys,
        )
    }

    @Test
    fun `reset keeps accumulated stats`() {
        val host = hostWith(
            listOf(card("a", CardKind.HISTORY), card("a", CardKind.RELIC)),
        )
        host.accept(FeedEvent.Reset)
        assertEquals(1, host.stats().deduped)
    }
}
