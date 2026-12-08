package io.legado.app.core.host.hitjump

import io.legado.app.core.host.hitjump.HitjumpHost
import io.legado.app.core.host.hitjump.HitjumpStats
import io.legado.app.core.host.hitjump.JumpEvent
import io.legado.app.core.host.hitjump.JumpHostState
import io.legado.app.core.host.hitjump.JumpHit
import io.legado.app.core.host.hitjump.JumpMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * hitjump 命中跳转游标纯 JVM 单测。
 *
 * 覆盖：载入就绪、Next / Prev 步进、头尾回绕、直跳合法与越界、空清单拦截、
 * 清空降级、到达回执、复位与统计对账。
 */
class HitjumpHostTest {

    private fun host(): HitjumpHost = HitjumpHost()

    private fun snap(state: JumpHostState) = when (state) {
        is JumpHostState.Ready -> state.snapshot
        is JumpHostState.Degraded -> state.snapshot
        is JumpHostState.Empty -> state.snapshot
        is JumpHostState.Failed -> state.snapshot
    }

    private fun three(): List<JumpHit> = listOf(
        JumpHit(0, 10),
        JumpHit(0, 20),
        JumpHit(1, 30),
    )

    // 正例①：载入清单就绪，游标落在首条，段号与段内偏移随首条给出。
    @Test
    fun `set hits ready on first`() {
        val h = host()
        val state = h.dispatch(JumpEvent.SetHits(three()))
        assertTrue(state is JumpHostState.Ready)
        val snap = snap(state)
        assertEquals(0, snap.targetIndex)
        assertEquals(0, snap.segmentIndex)
        assertEquals(10, snap.offsetInSegment)
        assertEquals(3, snap.hitCount)
    }

    // 正例②：Next 步进到下一条，偏移随目标命中更新。
    @Test
    fun `next advances index`() {
        val h = host()
        h.dispatch(JumpEvent.SetHits(three()))
        val state = h.dispatch(JumpEvent.Next)
        val snap = snap(state)
        assertEquals(1, snap.targetIndex)
        assertEquals(20, snap.offsetInSegment)
        assertFalse(snap.wrapped)
    }

    // 边界③：末条 Next 正向回绕到首条，置 wrapped。
    @Test
    fun `next wraps tail to head`() {
        val h = host()
        h.dispatch(JumpEvent.SetHits(three()))
        h.dispatch(JumpEvent.Next)
        h.dispatch(JumpEvent.Next)
        val state = h.dispatch(JumpEvent.Next)
        val snap = snap(state)
        assertEquals(0, snap.targetIndex)
        assertTrue(snap.wrapped)
        assertEquals(1L, h.stats().wrapped)
    }

    // 边界④：首条 Prev 反向回绕到末条，置 wrapped。
    @Test
    fun `prev wraps head to tail`() {
        val h = host()
        h.dispatch(JumpEvent.SetHits(three()))
        val state = h.dispatch(JumpEvent.Prev)
        val snap = snap(state)
        assertEquals(2, snap.targetIndex)
        assertEquals(30, snap.offsetInSegment)
        assertTrue(snap.wrapped)
    }

    // 正例⑤：Prev 正常递减，不回绕。
    @Test
    fun `prev decrements index`() {
        val h = host()
        h.dispatch(JumpEvent.SetHits(three()))
        h.dispatch(JumpEvent.Next)
        val state = h.dispatch(JumpEvent.Prev)
        assertEquals(0, snap(state).targetIndex)
        assertFalse(snap(state).wrapped)
    }

    // 正例⑥：JumpTo 直跳到指定序号，目标段号与偏移正确。
    @Test
    fun `jump to valid index`() {
        val h = host()
        h.dispatch(JumpEvent.SetHits(three()))
        val state = h.dispatch(JumpEvent.JumpTo(2))
        assertEquals(2, snap(state).targetIndex)
        assertEquals(1, snap(state).segmentIndex)
        assertEquals(30, snap(state).offsetInSegment)
        assertEquals(1L, h.stats().jumped)
    }

    // 非法⑦：JumpTo 负序号落 Failed，游标不动，计 rejected。
    @Test
    fun `jump to negative fails`() {
        val h = host()
        h.dispatch(JumpEvent.SetHits(three()))
        val state = h.dispatch(JumpEvent.JumpTo(-1))
        assertTrue(state is JumpHostState.Failed)
        assertEquals("outOfRange", (state as JumpHostState.Failed).reasonCode)
        assertEquals(JumpMark.INVALID, h.lastMark())
        assertEquals(1L, h.stats().rejected)
    }

    // 非法⑧：JumpTo 序号不小于清单长度，落 Failed。
    @Test
    fun `jump to too large fails`() {
        val h = host()
        h.dispatch(JumpEvent.SetHits(three()))
        val state = h.dispatch(JumpEvent.JumpTo(3))
        assertTrue(state is JumpHostState.Failed)
        assertEquals("outOfRange", h.lastReason())
    }

    // 非法⑨：空清单发起 Next 被拦截，状态保持 Empty。
    @Test
    fun `next on empty rejected`() {
        val h = host()
        val state = h.dispatch(JumpEvent.Next)
        assertEquals(JumpMark.INVALID, h.lastMark())
        assertEquals("noHits", h.lastReason())
        assertTrue(state is JumpHostState.Empty)
        assertEquals(1L, h.stats().rejected)
    }

    // 边界⑩：曾有命中后清空清单，落 Degraded。
    @Test
    fun `empty after hits degrades`() {
        val h = host()
        h.dispatch(JumpEvent.SetHits(three()))
        val state = h.dispatch(JumpEvent.SetHits(emptyList()))
        assertTrue(state is JumpHostState.Degraded)
        assertEquals(0, snap(state).hitCount)
    }

    // 正例⑪：Arrived 收口 pendingJump 标志。
    @Test
    fun `arrived clears pending jump`() {
        val h = host()
        h.dispatch(JumpEvent.SetHits(three()))
        h.dispatch(JumpEvent.Next)
        assertTrue(snap(h.state()).pendingJump)
        val state = h.dispatch(JumpEvent.Arrived)
        assertFalse(snap(state).pendingJump)
        assertEquals(1L, h.stats().arrived)
    }

    // 边界⑫：Reset 回到初始空态。
    @Test
    fun `reset returns to empty`() {
        val h = host()
        h.dispatch(JumpEvent.SetHits(three()))
        h.dispatch(JumpEvent.Next)
        h.dispatch(JumpEvent.Reset)
        assertTrue(h.state() is JumpHostState.Empty)
        assertEquals(-1, snap(h.state()).targetIndex)
    }

    // 对账⑬：目标命中的段号与段内偏移随快照可读。
    @Test
    fun `target segment and offset readable`() {
        val h = host()
        h.dispatch(JumpEvent.SetHits(three()))
        h.dispatch(JumpEvent.JumpTo(1))
        val snap = snap(h.state())
        assertEquals(0, snap.segmentIndex)
        assertEquals(20, snap.offsetInSegment)
    }

    // 对账⑭：统计快照键名固定；Empty 基线与实测不同对象。
    @Test
    fun `stats snapshot keys and empty baseline`() {
        val h = host()
        h.dispatch(JumpEvent.SetHits(three()))
        h.dispatch(JumpEvent.Next)
        val stats: HitjumpStats = h.stats()
        assertEquals(
            setOf("events", "rejected", "stepped", "wrapped", "jumped", "arrived"),
            stats.snapshot().keys,
        )
        assertFalse(HitjumpStats.Empty === stats)
        assertEquals(0, HitjumpStats.Empty.snapshot()["stepped"])
    }

    // 对账 · 显式状态枚举回查：初始空闲、载入就绪、越界直跳 Failed。
    @Test
    fun `stage reflects empty ready and failed`() {
        val h = host()
        assertEquals(JumpStage.Empty, h.stage())
        h.dispatch(JumpEvent.SetHits(three()))
        assertEquals(JumpStage.Ready, h.stage())
        h.dispatch(JumpEvent.JumpTo(3))
        assertEquals(JumpStage.Failed, h.stage())
    }

    // 对账 · 复位不清累计：事件数与步进次数保留，状态回到空闲。
    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        h.dispatch(JumpEvent.SetHits(three()))
        h.dispatch(JumpEvent.Next)
        h.dispatch(JumpEvent.Reset)
        assertEquals(2L, h.stats().events)
        assertEquals(1L, h.stats().stepped)
        assertTrue(h.state() is JumpHostState.Empty)
    }
}
