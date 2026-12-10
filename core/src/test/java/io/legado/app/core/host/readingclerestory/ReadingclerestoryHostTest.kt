package io.legado.app.core.host.readingclerestory

import io.legado.app.core.host.readingclerestory.ReadingclerestoryEvent
import io.legado.app.core.host.readingclerestory.ReadingclerestoryHost
import io.legado.app.core.host.readingclerestory.ReadingclerestoryMark
import io.legado.app.core.host.readingclerestory.ReadingclerestoryStage
import io.legado.app.core.host.readingclerestory.ReadingclerestoryStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读高侧窗状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingclerestoryHostTest {

    @Test
    fun `fresh host starts empty with zero top light and no glare`() {
        val h = ReadingclerestoryHost()
        assertEquals(ReadingclerestoryStage.Empty, h.stage)
        assertEquals(0f, h.state.topLight, 1e-4f)
        assertFalse(h.state.glaring)
    }

    @Test
    fun `full band reaches full light and marks glaring`() {
        val h = ReadingclerestoryHost()
        h.dispatch(ReadingclerestoryEvent.SetHeight(800f))
        h.dispatch(ReadingclerestoryEvent.SetLength(2400f))
        // 800/800×0.5 = 0.5；2400/2400×0.5 = 0.5，合计 1.0；双超闸门判眩目。
        assertEquals(1f, h.state.topLight, 1e-4f)
        assertTrue(h.state.glaring)
        assertEquals(1, h.stats.glaringCount)
        assertEquals(ReadingclerestoryMark.GLARING, h.lastMark)
        assertEquals(ReadingclerestoryStage.Degraded, h.stage)
    }

    @Test
    fun `boundary height and length do not glare`() {
        val h = ReadingclerestoryHost()
        h.dispatch(ReadingclerestoryEvent.SetHeight(600f))
        h.dispatch(ReadingclerestoryEvent.SetLength(2000f))
        // 600/800×0.5 = 0.375；2000/2400×0.5 ≈ 0.4167，合计 ≈ 0.7917；等号不判眩目。
        assertEquals(0.7917f, h.state.topLight, 1e-3f)
        assertFalse(h.state.glaring)
        assertEquals(ReadingclerestoryStage.Ready, h.stage)
    }

    @Test
    fun `tall band with short length does not glare`() {
        val h = ReadingclerestoryHost()
        h.dispatch(ReadingclerestoryEvent.SetHeight(700f))
        h.dispatch(ReadingclerestoryEvent.SetLength(2000f))
        // 长度恰 2000 不大于 2000，眩目条件不成立。
        assertFalse(h.state.glaring)
        assertEquals(0, h.stats.glaringCount)
    }

    @Test
    fun `tall band with long band glares`() {
        val h = ReadingclerestoryHost()
        h.dispatch(ReadingclerestoryEvent.SetHeight(700f))
        h.dispatch(ReadingclerestoryEvent.SetLength(2400f))
        // 700/800×0.5 = 0.4375 + 0.5 = 0.9375；双超闸门判眩目。
        assertEquals(0.9375f, h.state.topLight, 1e-3f)
        assertTrue(h.state.glaring)
        assertEquals(1, h.stats.glaringCount)
    }

    @Test
    fun `height below hundred clamps to hundred and counts clamped`() {
        val h = ReadingclerestoryHost()
        h.dispatch(ReadingclerestoryEvent.SetHeight(50f))
        assertEquals(100f, h.state.spec.bandHeightDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingclerestoryMark.CLAMPED, h.lastMark)
        assertEquals(ReadingclerestoryStage.Degraded, h.stage)
    }

    @Test
    fun `height above eight hundred clamps to eight hundred`() {
        val h = ReadingclerestoryHost()
        h.dispatch(ReadingclerestoryEvent.SetHeight(900f))
        assertEquals(800f, h.state.spec.bandHeightDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `length below four hundred clamps to four hundred`() {
        val h = ReadingclerestoryHost()
        h.dispatch(ReadingclerestoryEvent.SetHeight(400f))
        h.dispatch(ReadingclerestoryEvent.SetLength(200f))
        assertEquals(400f, h.state.spec.bandLengthDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingclerestoryMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `length above twenty four hundred clamps to twenty four hundred`() {
        val h = ReadingclerestoryHost()
        h.dispatch(ReadingclerestoryEvent.SetHeight(400f))
        h.dispatch(ReadingclerestoryEvent.SetLength(3000f))
        assertEquals(2400f, h.state.spec.bandLengthDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertFalse(h.state.glaring)
    }

    @Test
    fun `repeating same height and length is idempotent`() {
        val h = ReadingclerestoryHost()
        h.dispatch(ReadingclerestoryEvent.SetHeight(400f))
        h.dispatch(ReadingclerestoryEvent.SetLength(1200f))
        h.dispatch(ReadingclerestoryEvent.SetHeight(400f))
        h.dispatch(ReadingclerestoryEvent.SetLength(1200f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingclerestoryMark.IDEMPOTENT, h.lastMark)
        // 400/800×0.5 = 0.25；1200/2400×0.5 = 0.25，合计 0.5。
        assertEquals(0.5f, h.state.topLight, 1e-3f)
    }

    @Test
    fun `length before height is rejected and stays empty`() {
        val h = ReadingclerestoryHost()
        h.dispatch(ReadingclerestoryEvent.SetLength(1200f))
        assertEquals(ReadingclerestoryStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingclerestoryMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite height enters failed and later events are rejected`() {
        val h = ReadingclerestoryHost()
        h.dispatch(ReadingclerestoryEvent.SetHeight(400f))
        h.dispatch(ReadingclerestoryEvent.SetHeight(Float.NaN))
        assertEquals(ReadingclerestoryStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingclerestoryEvent.SetHeight(400f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingclerestoryMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite length enters failed`() {
        val h = ReadingclerestoryHost()
        h.dispatch(ReadingclerestoryEvent.SetHeight(400f))
        h.dispatch(ReadingclerestoryEvent.SetLength(Float.POSITIVE_INFINITY))
        assertEquals(ReadingclerestoryStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingclerestoryHost()
        h.dispatch(ReadingclerestoryEvent.SetHeight(800f))
        h.dispatch(ReadingclerestoryEvent.SetLength(2400f))
        h.dispatch(ReadingclerestoryEvent.Reset)
        assertEquals(ReadingclerestoryStage.Empty, h.stage)
        assertEquals(0f, h.state.topLight, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingclerestoryHost()
        h.dispatch(ReadingclerestoryEvent.SetHeight(50f))
        h.dispatch(ReadingclerestoryEvent.SetHeight(400f))
        assertEquals(ReadingclerestoryStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingclerestoryHost()
        h.dispatch(ReadingclerestoryEvent.SetHeight(50f))
        h.dispatch(ReadingclerestoryEvent.SetLength(1200f))
        h.dispatch(ReadingclerestoryEvent.SetLength(1200f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingclerestoryStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingclerestoryHost()
        h.dispatch(ReadingclerestoryEvent.SetHeight(400f))
        h.dispatch(ReadingclerestoryEvent.SetLength(1200f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设高度、长度取下限 400，采光 = 800/800×0.5 + 400/2400×0.5 ≈ 0.5833，不眩目。
    @Test
    fun `height only blends length lower bound part`() {
        val h = ReadingclerestoryHost()
        h.dispatch(ReadingclerestoryEvent.SetHeight(800f))
        assertEquals(0.5833f, h.state.topLight, 1e-3f)
        assertFalse(h.state.glaring)
    }
}
