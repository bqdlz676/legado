package io.legado.app.core.host.hitspan

import io.legado.app.core.host.hitspan.HitspanHost
import io.legado.app.core.host.hitspan.HitspanStats
import io.legado.app.core.host.hitspan.SpanEvent
import io.legado.app.core.host.hitspan.SpanHostState
import io.legado.app.core.host.hitspan.SpanMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * hitspan 命中区间扫描纯 JVM 单测。
 *
 * 覆盖：单 / 多命中偏移、ASCII 大小写折叠、重叠命中、首尾边界、中文逐字比较、
 * 零命中、空正文、空关键词、关键词过长、200 条钳位截断、复位与统计对账。
 */
class HitspanHostTest {

    private fun host(): HitspanHost = HitspanHost()

    private fun snap(state: SpanHostState) = when (state) {
        is SpanHostState.Ready -> state.snapshot
        is SpanHostState.Degraded -> state.snapshot
        is SpanHostState.Empty -> state.snapshot
        is SpanHostState.Failed -> state.snapshot
    }

    // 正例①：单条命中，起止偏移逐字断言。
    @Test
    fun `single match offsets`() {
        val h = host()
        val state = h.dispatch(SpanEvent.Scan("中华大地", "大地", 1000L))
        assertTrue(state is SpanHostState.Ready)
        val snap = snap(state)
        assertEquals(1, snap.totalMatches)
        // “大地”在“中华大地”的起始偏移为 2（“中华”占 2 字）
        assertEquals(2, snap.spans[0].start)
        assertEquals(2, snap.spans[0].end)
    }

    // 正例②：多处命中，偏移按出现顺序排列。
    @Test
    fun `multiple matches offsets in order`() {
        val h = host()
        val state = h.dispatch(SpanEvent.Scan("ab ab ab", "ab", 1000L))
        val snap = snap(state)
        assertEquals(3, snap.totalMatches)
        assertEquals(0, snap.spans[0].start)
        assertEquals(3, snap.spans[1].start)
        assertEquals(6, snap.spans[2].start)
    }

    // 正例③：ASCII 大小写折叠，大写关键词命中小写正文。
    @Test
    fun `ascii case insensitive uppercase keyword`() {
        val h = host()
        val state = h.dispatch(SpanEvent.Scan("abc ABC", "ABC", 1000L))
        val snap = snap(state)
        assertEquals(2, snap.totalMatches)
        assertEquals(0, snap.spans[0].start)
        assertEquals(4, snap.spans[1].start)
    }

    // 正例④：小写关键词命中大写正文，折叠方向对称。
    @Test
    fun `ascii case insensitive lowercase keyword`() {
        val h = host()
        val state = h.dispatch(SpanEvent.Scan("ABC abc", "abc", 1000L))
        assertEquals(2, snap(state).totalMatches)
    }

    // 边界⑤：重叠位置同样登记命中（aa 落 aaa 两处）。
    @Test
    fun `overlapping matches both recorded`() {
        val h = host()
        val state = h.dispatch(SpanEvent.Scan("aaa", "aa", 1000L))
        val snap = snap(state)
        assertEquals(2, snap.totalMatches)
        assertEquals(0, snap.spans[0].start)
        assertEquals(1, snap.spans[1].start)
    }

    // 边界⑥：命中落在正文最首与最尾，偏移正确。
    @Test
    fun `match at head and tail`() {
        val h = host()
        val head = h.dispatch(SpanEvent.Scan("abc", "ab", 1000L))
        assertEquals(0, snap(head).spans[0].start)
        assertEquals(2, snap(head).spans[0].end)
        val tail = h.dispatch(SpanEvent.Scan("abc", "bc", 1000L))
        assertEquals(1, snap(tail).spans[0].start)
        assertEquals(3, snap(tail).spans[0].end)
    }

    // 正例⑦：非 ASCII 中文按原码逐字比较，命中区间正确。
    @Test
    fun `cjk exact match`() {
        val h = host()
        val state = h.dispatch(SpanEvent.Scan("中华人民共和国", "人民", 1000L))
        val span = snap(state).spans[0]
        assertEquals(2, span.start)
        assertEquals(4, span.end)
    }

    // 边界⑧：正文无命中，落 Empty，命中总数为零。
    @Test
    fun `no match is empty`() {
        val h = host()
        val state = h.dispatch(SpanEvent.Scan("甲乙丙丁", "戊己", 1000L))
        assertTrue(state is SpanHostState.Empty)
        assertEquals(0, snap(state).totalMatches)
        assertEquals(0, snap(state).keptCount)
    }

    // 非法⑨：空正文被拦截，落 Empty，计 rejected。
    @Test
    fun `empty text rejected`() {
        val h = host()
        val state = h.dispatch(SpanEvent.Scan("", "词", 1000L))
        assertTrue(state is SpanHostState.Empty)
        assertEquals(SpanMark.INVALID, h.lastMark())
        assertEquals("emptyText", h.lastReason())
        assertEquals(1L, h.stats().rejected)
    }

    // 非法⑩：空关键词被拦截，落 Empty，计 rejected。
    @Test
    fun `empty keyword rejected`() {
        val h = host()
        val state = h.dispatch(SpanEvent.Scan("一段正文", "", 1000L))
        assertTrue(state is SpanHostState.Empty)
        assertEquals("emptyKeyword", h.lastReason())
        assertEquals(1L, h.stats().rejected)
    }

    // 非法⑪：关键词长于正文，落 Failed，计 rejected。
    @Test
    fun `keyword longer than text fails`() {
        val h = host()
        val state = h.dispatch(SpanEvent.Scan("短", "更长的词", 1000L))
        assertTrue(state is SpanHostState.Failed)
        assertEquals("keywordTooLong", (state as SpanHostState.Failed).reasonCode)
        assertEquals(SpanMark.INVALID, h.lastMark())
    }

    // 边界⑫：201 条命中钳位到 200，置截断标记，落 Degraded。
    @Test
    fun `clamped to two hundred and degraded`() {
        val h = host()
        val text = "x".repeat(201)
        val state = h.dispatch(SpanEvent.Scan(text, "x", 1000L))
        assertTrue(state is SpanHostState.Degraded)
        val snap = snap(state)
        assertEquals(201, snap.totalMatches)
        assertEquals(200, snap.keptCount)
        assertTrue(snap.truncated)
        assertEquals(1L, h.stats().truncated)
        assertEquals(200L, h.stats().kept)
    }

    // 边界⑬：关键词与正文等长且命中，保留唯一区间。
    @Test
    fun `equal length match`() {
        val h = host()
        val state = h.dispatch(SpanEvent.Scan("词", "词", 1000L))
        assertTrue(state is SpanHostState.Ready)
        assertEquals(1, snap(state).keptCount)
    }

    // 对账⑭：Reset 回到空态；统计快照键名固定；Empty 基线与实测不同对象。
    @Test
    fun `reset and stats snapshot keys`() {
        val h = host()
        h.dispatch(SpanEvent.Scan("ab ab", "ab", 1000L))
        h.dispatch(SpanEvent.Reset)
        assertTrue(h.state() is SpanHostState.Empty)
        val stats: HitspanStats = h.stats()
        assertEquals(
            setOf("events", "rejected", "scanned", "matches", "kept", "truncated"),
            stats.snapshot().keys,
        )
        assertFalse(HitspanStats.Empty === stats)
        assertEquals(0, HitspanStats.Empty.snapshot()["kept"])
    }

    // 对账⑮：扫描时刻原样留痕，不读系统钟。
    @Test
    fun `nowMs echoed`() {
        val h = host()
        val state = h.dispatch(SpanEvent.Scan("正文", "文", 4242L))
        assertEquals(4242L, snap(state).nowMs)
    }

    // 对账 · 显式状态枚举回查：初始空闲、命中 Ready、关键词过长 Failed。
    @Test
    fun `stage reflects empty ready and failed`() {
        val h = host()
        assertEquals(SpanStage.Empty, h.stage())
        h.dispatch(SpanEvent.Scan("abc", "ab", 1000L))
        assertEquals(SpanStage.Ready, h.stage())
        h.dispatch(SpanEvent.Scan("短", "更长的词", 1000L))
        assertEquals(SpanStage.Failed, h.stage())
    }

    // 对账 · 复位不清累计：事件数、扫描轮次与命中总数保留。
    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        h.dispatch(SpanEvent.Scan("ab ab", "ab", 1000L))
        h.dispatch(SpanEvent.Reset)
        assertEquals(2L, h.stats().events)
        assertEquals(1L, h.stats().scanned)
        assertEquals(2L, h.stats().matches)
        assertTrue(h.state() is SpanHostState.Empty)
    }
}
