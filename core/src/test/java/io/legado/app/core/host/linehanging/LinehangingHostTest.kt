package io.legado.app.core.host.linehanging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** linehanging 标点避头尾纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class LinehangingHostTest {

    @Test
    fun `plain cut keeps cut and lands ready`() {
        val h = LinehangingHost()
        h.dispatch(LinehangingEvent.Analyze("你好世界", 2, 1000L))
        val d = h.state.entries.first()
        assertEquals(2, d.originalCut)
        assertEquals(2, d.adjustedCut)
        assertEquals(HangingAction.Keep, d.headAction)
        assertEquals(HangingAction.Keep, d.tailAction)
        assertEquals(LinehangingStage.Ready, h.stage)
    }

    @Test
    fun `head closing punctuation hangs forward`() {
        val h = LinehangingHost()
        h.dispatch(LinehangingEvent.Analyze("他说道：「你好」再见", 7, 1000L))
        val d = h.state.entries.first()
        assertEquals(HangingAction.Hang, d.headAction)
        assertEquals(8, d.adjustedCut)
        assertEquals(LinehangingMark.HANG, h.lastMark)
    }

    @Test
    fun `tail opening bracket hangs back`() {
        val h = LinehangingHost()
        h.dispatch(LinehangingEvent.Analyze("引言「起头来", 3, 1000L))
        val d = h.state.entries.first()
        assertEquals(HangingAction.Hang, d.tailAction)
        assertEquals(2, d.adjustedCut)
        assertEquals(LinehangingMark.HANG, h.lastMark)
    }

    @Test
    fun `adjacent closing marks squeeze without moving cut`() {
        val h = LinehangingHost()
        h.dispatch(LinehangingEvent.Analyze("！？什么", 1, 1000L))
        val d = h.state.entries.first()
        assertEquals(HangingAction.Squeeze, d.headAction)
        assertEquals(1, d.adjustedCut)
        assertEquals(LinehangingMark.SQUEEZE, h.lastMark)
        assertEquals(1, h.stats.squeezeCount)
    }

    @Test
    fun `both side hang conflict degrades`() {
        val h = LinehangingHost()
        h.dispatch(LinehangingEvent.Analyze("「」", 1, 1000L))
        val d = h.state.entries.first()
        assertTrue(d.bothConflict)
        assertEquals(LinehangingStage.Degraded, h.stage)
        assertEquals(LinehangingMark.CONFLICT, h.lastMark)
        assertEquals(1, h.stats.conflictCount)
    }

    @Test
    fun `cut at zero has absent tail and keeps head`() {
        val h = LinehangingHost()
        h.dispatch(LinehangingEvent.Analyze("首行", 0, 1000L))
        val d = h.state.entries.first()
        assertEquals(Char(0), d.tailChar)
        assertEquals(HangingAction.Keep, d.tailAction)
        assertEquals(0, d.adjustedCut)
        assertEquals(LinehangingStage.Ready, h.stage)
    }

    @Test
    fun `cut at length has absent head and keeps tail`() {
        val h = LinehangingHost()
        h.dispatch(LinehangingEvent.Analyze("末行", 2, 1000L))
        val d = h.state.entries.first()
        assertEquals(Char(0), d.headChar)
        assertEquals(HangingAction.Keep, d.headAction)
        assertEquals(2, d.adjustedCut)
    }

    @Test
    fun `leading closing mark at zero hangs forward`() {
        val h = LinehangingHost()
        h.dispatch(LinehangingEvent.Analyze("。开头", 0, 1000L))
        val d = h.state.entries.first()
        assertEquals(HangingAction.Hang, d.headAction)
        assertEquals(1, d.adjustedCut)
    }

    @Test
    fun `empty text lands empty`() {
        val h = LinehangingHost()
        h.dispatch(LinehangingEvent.Analyze("", 0, 1000L))
        assertEquals(LinehangingStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `negative cut index fails`() {
        val h = LinehangingHost()
        h.dispatch(LinehangingEvent.Analyze("正文", -1, 1000L))
        assertEquals(LinehangingStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `cut beyond length fails`() {
        val h = LinehangingHost()
        h.dispatch(LinehangingEvent.Analyze("abc", 4, 1000L))
        assertEquals(LinehangingStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `reset returns to empty`() {
        val h = LinehangingHost()
        h.dispatch(LinehangingEvent.Analyze("你好世界", 2, 1000L))
        h.dispatch(LinehangingEvent.Reset)
        assertEquals(LinehangingStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `rejected after failed stage keeps counting rejections`() {
        val h = LinehangingHost()
        h.dispatch(LinehangingEvent.Analyze("正文", -1, 1000L))
        h.dispatch(LinehangingEvent.Analyze("正文", 2, 1000L))
        assertEquals(LinehangingStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(LinehangingMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot baseline zeros and records counters`() {
        val h = LinehangingHost()
        h.dispatch(LinehangingEvent.Analyze("！？什么", 1, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["squeezeCount"])
        assertTrue(LinehangingStats.Empty.snapshot().values.all { it == 0 })
    }
}
