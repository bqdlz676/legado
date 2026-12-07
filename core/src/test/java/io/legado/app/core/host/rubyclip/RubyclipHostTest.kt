package io.legado.app.core.host.rubyclip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** rubyclip 注音裁切纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class RubyclipHostTest {

    @Test
    fun `ruby within text width keeps full ratio`() {
        val h = RubyclipHost()
        h.dispatch(RubyclipEvent.Clip(80, 100, 4, 20, 300, 1000L))
        assertEquals(RubyclipStage.Ready, h.stage)
        assertEquals(RubyClipMark.FIT, h.lastMark)
        assertEquals(1000, h.state.ratio)
        assertFalse(h.state.truncated)
        assertEquals(4, h.state.keptChars)
        assertEquals(0, h.state.droppedChars)
    }

    @Test
    fun `over wide ruby scales by floor ratio`() {
        val h = RubyclipHost()
        h.dispatch(RubyclipEvent.Clip(200, 100, 4, 20, 300, 1000L))
        assertEquals(RubyclipStage.Degraded, h.stage)
        assertEquals(RubyClipMark.SCALED, h.lastMark)
        assertEquals(500, h.state.ratio)
        assertFalse(h.state.truncated)
        assertEquals(4, h.state.keptChars)
    }

    @Test
    fun `below floor ratio clips and keeps width fitting chars`() {
        val h = RubyclipHost()
        h.dispatch(RubyclipEvent.Clip(400, 100, 10, 30, 300, 1000L))
        assertEquals(RubyclipStage.Degraded, h.stage)
        assertEquals(RubyClipMark.CLIPPED, h.lastMark)
        assertTrue(h.state.truncated)
        assertEquals(300, h.state.ratio)
        assertEquals(3, h.state.keptChars)
        assertEquals(7, h.state.droppedChars)
    }

    @Test
    fun `non positive text width fails`() {
        val h = RubyclipHost()
        h.dispatch(RubyclipEvent.Clip(80, 0, 4, 20, 300, 1000L))
        assertEquals(RubyclipStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `zero char count lands empty`() {
        val h = RubyclipHost()
        h.dispatch(RubyclipEvent.Clip(80, 100, 0, 20, 300, 1000L))
        assertEquals(RubyclipStage.Empty, h.stage)
        assertEquals(0, h.state.keptChars)
    }

    @Test
    fun `min ratio out of range fails`() {
        val h = RubyclipHost()
        h.dispatch(RubyclipEvent.Clip(200, 100, 4, 20, 1001, 1000L))
        assertEquals(RubyclipStage.Failed, h.stage)
        assertEquals(RubyClipMark.FAILED, h.lastMark)
    }

    @Test
    fun `dropped chars equal count minus kept`() {
        val h = RubyclipHost()
        h.dispatch(RubyclipEvent.Clip(400, 100, 10, 30, 300, 1000L))
        assertEquals(10, h.state.keptChars + h.state.droppedChars)
    }

    @Test
    fun `ratio stays within zero to thousand`() {
        val h = RubyclipHost()
        h.dispatch(RubyclipEvent.Clip(999, 1, 2, 1, 0, 1000L))
        assertTrue(h.state.ratio in 0..1000)
    }

    @Test
    fun `reset returns to empty`() {
        val h = RubyclipHost()
        h.dispatch(RubyclipEvent.Clip(200, 100, 4, 20, 300, 1000L))
        h.dispatch(RubyclipEvent.Reset)
        assertEquals(RubyclipStage.Empty, h.stage)
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `clipped kept count never exceeds source count`() {
        val h = RubyclipHost()
        h.dispatch(RubyclipEvent.Clip(400, 100, 3, 10, 300, 1000L))
        assertEquals(3, h.state.keptChars)
        assertEquals(0, h.state.droppedChars)
    }

    @Test
    fun `negative char count fails`() {
        val h = RubyclipHost()
        h.dispatch(RubyclipEvent.Clip(80, 100, -1, 20, 300, 1000L))
        assertEquals(RubyclipStage.Failed, h.stage)
        assertEquals(RubyClipMark.FAILED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `equal ruby and text width counts fit`() {
        val h = RubyclipHost()
        h.dispatch(RubyclipEvent.Clip(100, 100, 5, 20, 300, 1000L))
        assertEquals(RubyClipMark.FIT, h.lastMark)
        assertEquals(1000, h.state.ratio)
    }

    @Test
    fun `stats snapshot baseline zeros and records scaled`() {
        val h = RubyclipHost()
        h.dispatch(RubyclipEvent.Clip(200, 100, 4, 20, 300, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["scaledBatches"])
        assertTrue(RubyclipStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `failed host rejects following dispatch`() {
        val h = RubyclipHost()
        h.dispatch(RubyclipEvent.Clip(80, -1, 4, 20, 300, 1000L))
        h.dispatch(RubyclipEvent.Clip(80, 100, 4, 20, 300, 2000L))
        assertEquals(RubyclipStage.Failed, h.stage)
        assertEquals(RubyClipMark.REJECTED, h.lastMark)
        assertEquals(2, h.stats.rejectedCount)
    }
}
