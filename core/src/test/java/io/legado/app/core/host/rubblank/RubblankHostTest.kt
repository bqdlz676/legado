package io.legado.app.core.host.rubblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** rubblank 拓印空态兜底纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class RubblankHostTest {

    @Test
    fun `paper zero outranks pad zero`() {
        val h = RubblankHost()
        h.dispatch(RubblankEvent.Assess(0, 0, 500, 1000L))
        assertEquals(BlankKind.PaperZero, h.state.kind)
        assertEquals(RubblankStage.Empty, h.stage)
        assertEquals("rub.blank.paper_zero", h.state.messageKey)
        assertEquals(BlankMark.PAPER_ZERO, h.lastMark)
    }

    @Test
    fun `pad zero yields pad blank key`() {
        val h = RubblankHost()
        h.dispatch(RubblankEvent.Assess(500, 0, 500, 1000L))
        assertEquals(BlankKind.PadZero, h.state.kind)
        assertEquals(RubblankStage.Empty, h.stage)
        assertEquals("rub.blank.pad_zero", h.state.messageKey)
        assertEquals(BlankMark.PAD_ZERO, h.lastMark)
    }

    @Test
    fun `negative pressure fails force illegal`() {
        val h = RubblankHost()
        h.dispatch(RubblankEvent.Assess(500, 30, -1, 1000L))
        assertEquals(RubblankStage.Failed, h.stage)
        assertEquals(BlankKind.ForceIllegal, h.state.kind)
        assertEquals("rub.blank.force_illegal", h.state.messageKey)
        assertEquals(BlankMark.FORCE_ILLEGAL, h.lastMark)
    }

    @Test
    fun `pressure over upper bound fails force illegal`() {
        val h = RubblankHost()
        h.dispatch(RubblankEvent.Assess(500, 30, 1001, 1000L))
        assertEquals(RubblankStage.Failed, h.stage)
        assertEquals(BlankKind.ForceIllegal, h.state.kind)
        assertEquals(BlankMark.FORCE_ILLEGAL, h.lastMark)
    }

    @Test
    fun `valid input lands ready none`() {
        val h = RubblankHost()
        h.dispatch(RubblankEvent.Assess(500, 30, 500, 1000L))
        assertEquals(BlankKind.None, h.state.kind)
        assertEquals(RubblankStage.Ready, h.stage)
        assertEquals("", h.state.messageKey)
    }

    @Test
    fun `pressure zero boundary is valid`() {
        val h = RubblankHost()
        h.dispatch(RubblankEvent.Assess(500, 30, 0, 1000L))
        assertEquals(RubblankStage.Ready, h.stage)
        assertEquals(BlankKind.None, h.state.kind)
    }

    @Test
    fun `pressure upper bound is valid`() {
        val h = RubblankHost()
        h.dispatch(RubblankEvent.Assess(500, 30, 1000, 1000L))
        assertEquals(RubblankStage.Ready, h.stage)
        assertEquals(BlankMark.OK, h.lastMark)
    }

    @Test
    fun `paper zero suggestion concrete`() {
        val h = RubblankHost()
        h.dispatch(RubblankEvent.Assess(0, 30, 500, 1000L))
        assertTrue(h.state.suggestion.startsWith("纸幅为零"))
    }

    @Test
    fun `pad zero suggestion concrete`() {
        val h = RubblankHost()
        h.dispatch(RubblankEvent.Assess(500, 0, 500, 1000L))
        assertTrue(h.state.suggestion.startsWith("拓包为零"))
    }

    @Test
    fun `force illegal suggestion concrete`() {
        val h = RubblankHost()
        h.dispatch(RubblankEvent.Assess(500, 30, -1, 1000L))
        assertTrue(h.state.suggestion.startsWith("压印力越界"))
    }

    @Test
    fun `reset returns to ready none`() {
        val h = RubblankHost()
        h.dispatch(RubblankEvent.Assess(0, 0, 500, 1000L))
        h.dispatch(RubblankEvent.Reset)
        assertEquals(RubblankStage.Ready, h.stage)
        assertEquals(BlankKind.None, h.state.kind)
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `paper zero stat increments and snapshot baseline zeros`() {
        val h = RubblankHost()
        h.dispatch(RubblankEvent.Assess(0, 30, 500, 1000L))
        assertEquals(1, h.stats.paperZeroCount)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertTrue(RubblankStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `failed host rejects following dispatch`() {
        val h = RubblankHost()
        h.dispatch(RubblankEvent.Assess(500, 30, -1, 1000L))
        h.dispatch(RubblankEvent.Assess(500, 30, 500, 2000L))
        assertEquals(RubblankStage.Failed, h.stage)
        assertEquals(BlankMark.REJECTED, h.lastMark)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `force illegal wins over paper zero`() {
        val h = RubblankHost()
        h.dispatch(RubblankEvent.Assess(0, 30, -1, 1000L))
        assertEquals(RubblankStage.Failed, h.stage)
        assertEquals(BlankKind.ForceIllegal, h.state.kind)
        assertEquals("rub.blank.force_illegal", h.state.messageKey)
    }

    @Test
    fun `pad zero stat increments`() {
        val h = RubblankHost()
        h.dispatch(RubblankEvent.Assess(500, 0, 500, 1000L))
        assertEquals(1, h.stats.padZeroCount)
        assertEquals(0, h.stats.paperZeroCount)
    }

    @Test
    fun `negative paper width fails dirty`() {
        val h = RubblankHost()
        h.dispatch(RubblankEvent.Assess(-1, 30, 500, 1000L))
        assertEquals(RubblankStage.Failed, h.stage)
        assertEquals(BlankMark.FAILED, h.lastMark)
        assertTrue(h.reason.isNotEmpty())
    }
}
