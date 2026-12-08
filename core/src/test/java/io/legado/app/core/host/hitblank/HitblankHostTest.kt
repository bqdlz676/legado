package io.legado.app.core.host.hitblank

import io.legado.app.core.host.hitblank.BlankEvent
import io.legado.app.core.host.hitblank.BlankHostState
import io.legado.app.core.host.hitblank.BlankKind
import io.legado.app.core.host.hitblank.BlankMark
import io.legado.app.core.host.hitblank.HitblankHost
import io.legado.app.core.host.hitblank.HitblankStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * hitblank 搜索空态文案装配纯 JVM 单测。
 *
 * 覆盖：三场景文案键与建议键、长词无命中弱化、原始码识别、未知码 Failed、
 * 空闲复位、长度与时刻回显、分场景计数与统计对账。
 */
class HitblankHostTest {

    private fun host(): HitblankHost = HitblankHost()

    private fun snap(state: BlankHostState) = when (state) {
        is BlankHostState.Ready -> state.snapshot
        is BlankHostState.Degraded -> state.snapshot
        is BlankHostState.Empty -> state.snapshot
        is BlankHostState.Failed -> state.snapshot
    }

    // 正例①：关键词为空场景装配提示输入关键词的建议键。
    @Test
    fun `empty keyword maps copy and suggest keys`() {
        val h = host()
        val state = h.dispatch(BlankEvent.Report(BlankKind.EmptyKeyword, 0, 2000L))
        assertTrue(state is BlankHostState.Ready)
        val snap = snap(state)
        assertEquals("empty_keyword", snap.kindCode)
        assertEquals("hit.blank.empty_keyword", snap.copyKey)
        assertEquals("hit.blank.suggest.type_keyword", snap.suggestKey)
        assertTrue(snap.suggestable)
    }

    // 正例②：正文为空场景装配打开书籍的建议键。
    @Test
    fun `empty text maps copy and suggest keys`() {
        val h = host()
        val state = h.dispatch(BlankEvent.Report(BlankKind.EmptyText, 0, 2000L))
        val snap = snap(state)
        assertEquals("empty_text", snap.kindCode)
        assertEquals("hit.blank.empty_text", snap.copyKey)
        assertEquals("hit.blank.suggest.open_book", snap.suggestKey)
    }

    // 正例③：短词无命中落 Ready，给换短词建议。
    @Test
    fun `short no match ready`() {
        val h = host()
        val state = h.dispatch(BlankEvent.Report(BlankKind.NoMatch, 3, 2000L))
        assertTrue(state is BlankHostState.Ready)
        assertEquals("hit.blank.no_match", snap(state).copyKey)
        assertEquals("hit.blank.suggest.try_short", snap(state).suggestKey)
    }

    // 边界④：长词（长度 8）无命中落 Degraded 弱化引导。
    @Test
    fun `long no match degrades`() {
        val h = host()
        val state = h.dispatch(BlankEvent.Report(BlankKind.NoMatch, 8, 2000L))
        assertTrue(state is BlankHostState.Degraded)
        assertEquals(1L, h.stats().degraded)
    }

    // 正例⑤：原始登记码可映射到对应场景。
    @Test
    fun `raw known code maps scenario`() {
        val h = host()
        val state = h.dispatch(BlankEvent.ReportRaw("no_match", 4, 2000L))
        assertTrue(state is BlankHostState.Ready)
        assertEquals("no_match", snap(state).kindCode)
    }

    // 非法⑥：未登记场景码进入 Failed，计 rejected，原因码原样保留。
    @Test
    fun `unknown raw code fails`() {
        val h = host()
        val state = h.dispatch(BlankEvent.ReportRaw("blocked", 4, 2000L))
        assertTrue(state is BlankHostState.Failed)
        assertEquals("blocked", (state as BlankHostState.Failed).reasonCode)
        assertEquals(BlankMark.INVALID, h.lastMark())
        assertEquals(1L, h.stats().rejected)
    }

    // 边界⑦：空白原始码视为未知场景，Failed 原因码为空串。
    @Test
    fun `blank raw code fails empty reason`() {
        val h = host()
        val state = h.dispatch(BlankEvent.ReportRaw("   ", 0, 2000L))
        assertTrue(state is BlankHostState.Failed)
        assertEquals("", (state as BlankHostState.Failed).reasonCode)
    }

    // 边界⑧：Dismiss 回到空闲态，文案清空。
    @Test
    fun `dismiss returns to idle`() {
        val h = host()
        h.dispatch(BlankEvent.Report(BlankKind.EmptyText, 0, 2000L))
        val state = h.dispatch(BlankEvent.Dismiss)
        assertTrue(state is BlankHostState.Empty)
        assertEquals("", snap(state).copyKey)
        assertFalse(snap(state).suggestable)
    }

    // 边界⑨：Reset 回到空闲态，累计统计不清零。
    @Test
    fun `reset keeps stats`() {
        val h = host()
        h.dispatch(BlankEvent.Report(BlankKind.EmptyKeyword, 0, 2000L))
        h.dispatch(BlankEvent.Reset)
        assertTrue(h.state() is BlankHostState.Empty)
        assertTrue(h.stats().events >= 2)
        assertEquals(1L, h.stats().byEmptyKeyword)
    }

    // 正例⑩：关键词长度原样回显。
    @Test
    fun `keyword length echoed`() {
        val h = host()
        val state = h.dispatch(BlankEvent.Report(BlankKind.NoMatch, 5, 2000L))
        assertEquals(5, snap(state).keywordLength)
    }

    // 正例⑪：回执时刻入参原样留痕，不读系统钟。
    @Test
    fun `nowMs echoed`() {
        val h = host()
        val state = h.dispatch(BlankEvent.Report(BlankKind.EmptyText, 0, 7777L))
        assertEquals(7777L, snap(state).nowMs)
    }

    // 正例⑫：三场景分别累计到对应计数器。
    @Test
    fun `scenario counters recorded separately`() {
        val h = host()
        h.dispatch(BlankEvent.Report(BlankKind.EmptyKeyword, 0, 1L))
        h.dispatch(BlankEvent.Report(BlankKind.EmptyText, 0, 2L))
        h.dispatch(BlankEvent.Report(BlankKind.NoMatch, 3, 3L))
        assertEquals(1L, h.stats().byEmptyKeyword)
        assertEquals(1L, h.stats().byEmptyText)
        assertEquals(1L, h.stats().byNoMatch)
    }

    // 边界⑬：弱化后重新上报短词无命中，恢复 Ready。
    @Test
    fun `re report short match restores ready`() {
        val h = host()
        h.dispatch(BlankEvent.Report(BlankKind.NoMatch, 9, 1L))
        h.dispatch(BlankEvent.Report(BlankKind.NoMatch, 2, 2L))
        assertTrue(h.state() is BlankHostState.Ready)
    }

    // 对账⑭：统计快照键名固定；Empty 基线与实测不同对象。
    @Test
    fun `stats snapshot keys and empty baseline`() {
        val h = host()
        h.dispatch(BlankEvent.Report(BlankKind.NoMatch, 3, 2000L))
        val stats: HitblankStats = h.stats()
        assertEquals(
            setOf("events", "rejected", "byEmptyKeyword", "byEmptyText", "byNoMatch", "degraded"),
            stats.snapshot().keys,
        )
        assertFalse(HitblankStats.Empty === stats)
        assertEquals(0, HitblankStats.Empty.snapshot()["degraded"])
    }

    // 对账 · 显式状态枚举回查：初始空闲、合法上报 Ready、未知码 Failed。
    @Test
    fun `stage reflects empty ready and failed`() {
        val h = host()
        assertEquals(BlankStage.Empty, h.stage())
        h.dispatch(BlankEvent.Report(BlankKind.EmptyKeyword, 0, 1L))
        assertEquals(BlankStage.Ready, h.stage())
        h.dispatch(BlankEvent.ReportRaw("blocked", 4, 2L))
        assertEquals(BlankStage.Failed, h.stage())
    }

    // 对账 · 拦截原因码：未知码记 unknownScenario，合法上报后原因清空。
    @Test
    fun `last reason unknown then cleared`() {
        val h = host()
        h.dispatch(BlankEvent.ReportRaw("blocked", 4, 1L))
        assertEquals("unknownScenario", h.lastReason())
        h.dispatch(BlankEvent.Report(BlankKind.EmptyKeyword, 0, 2L))
        assertEquals("", h.lastReason())
    }
}
