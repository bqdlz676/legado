package io.legado.app.core.host.readingcubiculum

import io.legado.app.core.host.readingcubiculum.ReadingcubiculumEvent
import io.legado.app.core.host.readingcubiculum.ReadingcubiculumHost
import io.legado.app.core.host.readingcubiculum.ReadingcubiculumMark
import io.legado.app.core.host.readingcubiculum.ReadingcubiculumStage
import io.legado.app.core.host.readingcubiculum.ReadingcubiculumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读卧房状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcubiculumHostTest {

    @Test
    fun `fresh host starts empty with zero privacy and no stuffy`() {
        val h = ReadingcubiculumHost()
        assertEquals(ReadingcubiculumStage.Empty, h.stage)
        assertEquals(0f, h.state.privacy, 1e-4f)
        assertFalse(h.state.stuffy)
    }

    @Test
    fun `set couches seeds condition and leaves host non empty`() {
        val h = ReadingcubiculumHost()
        h.dispatch(ReadingcubiculumEvent.SetCouches(2))
        assertTrue(h.stage != ReadingcubiculumStage.Empty)
        assertEquals(2, h.state.spec.couchCount)
    }

    @Test
    fun `single couch and four windows land ready without stuffy`() {
        val h = ReadingcubiculumHost()
        h.dispatch(ReadingcubiculumEvent.SetCouches(1))
        h.dispatch(ReadingcubiculumEvent.SetWindows(4))
        // (4−1)/3×0.6 + (4−4)/4×0.4 = 0.6 + 0 = 0.6，不闷气。
        assertEquals(0.6f, h.state.privacy, 1e-4f)
        assertFalse(h.state.stuffy)
        assertEquals(ReadingcubiculumStage.Ready, h.stage)
    }

    @Test
    fun `privacy blends couch and window parts`() {
        val h = ReadingcubiculumHost()
        h.dispatch(ReadingcubiculumEvent.SetCouches(2))
        h.dispatch(ReadingcubiculumEvent.SetWindows(2))
        // (4−2)/3×0.6 + (4−2)/4×0.4 = 0.4 + 0.2 = 0.6。
        assertEquals(0.6f, h.state.privacy, 1e-4f)
    }

    @Test
    fun `couches below one clamps to one and counts clamped`() {
        val h = ReadingcubiculumHost()
        h.dispatch(ReadingcubiculumEvent.SetCouches(0))
        assertEquals(1, h.state.spec.couchCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingcubiculumMark.CLAMPED, h.lastMark)
        assertEquals(ReadingcubiculumStage.Degraded, h.stage)
    }

    @Test
    fun `couches above four clamps to four`() {
        val h = ReadingcubiculumHost()
        h.dispatch(ReadingcubiculumEvent.SetCouches(6))
        assertEquals(4, h.state.spec.couchCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `windows below zero clamps to zero`() {
        val h = ReadingcubiculumHost()
        h.dispatch(ReadingcubiculumEvent.SetCouches(2))
        h.dispatch(ReadingcubiculumEvent.SetWindows(-1))
        assertEquals(0, h.state.spec.windowCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingcubiculumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `windows above four clamps to four`() {
        val h = ReadingcubiculumHost()
        h.dispatch(ReadingcubiculumEvent.SetCouches(2))
        h.dispatch(ReadingcubiculumEvent.SetWindows(7))
        assertEquals(4, h.state.spec.windowCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `zero windows is flagged stuffy`() {
        val h = ReadingcubiculumHost()
        h.dispatch(ReadingcubiculumEvent.SetCouches(2))
        h.dispatch(ReadingcubiculumEvent.SetWindows(0))
        // (4−2)/3×0.6 + (4−0)/4×0.4 = 0.4 + 0.4 = 0.8。
        assertTrue(h.state.stuffy)
        assertEquals(1, h.stats.stuffyCount)
        assertEquals(ReadingcubiculumMark.STUFFY, h.lastMark)
        assertEquals(ReadingcubiculumStage.Degraded, h.stage)
    }

    @Test
    fun `one window is not stuffy`() {
        val h = ReadingcubiculumHost()
        h.dispatch(ReadingcubiculumEvent.SetCouches(2))
        h.dispatch(ReadingcubiculumEvent.SetWindows(1))
        // 0.4 + (4−1)/4×0.4 = 0.4 + 0.3 = 0.7，等于 0 才判闷气。
        assertEquals(0.7f, h.state.privacy, 1e-4f)
        assertFalse(h.state.stuffy)
        assertEquals(0, h.stats.stuffyCount)
    }

    @Test
    fun `repeating same couches and windows is idempotent`() {
        val h = ReadingcubiculumHost()
        h.dispatch(ReadingcubiculumEvent.SetCouches(2))
        h.dispatch(ReadingcubiculumEvent.SetWindows(2))
        h.dispatch(ReadingcubiculumEvent.SetCouches(2))
        h.dispatch(ReadingcubiculumEvent.SetWindows(2))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingcubiculumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.6f, h.state.privacy, 1e-4f)
    }

    @Test
    fun `windows before couches is rejected and stays empty`() {
        val h = ReadingcubiculumHost()
        h.dispatch(ReadingcubiculumEvent.SetWindows(2))
        assertEquals(ReadingcubiculumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcubiculumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingcubiculumHost()
        h.dispatch(ReadingcubiculumEvent.SetCouches(2))
        h.dispatch(ReadingcubiculumEvent.SetWindows(2))
        h.dispatch(ReadingcubiculumEvent.Reset)
        assertEquals(ReadingcubiculumStage.Empty, h.stage)
        assertEquals(0f, h.state.privacy, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingcubiculumHost()
        h.dispatch(ReadingcubiculumEvent.SetCouches(6))
        h.dispatch(ReadingcubiculumEvent.SetCouches(2))
        assertEquals(ReadingcubiculumStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcubiculumHost()
        h.dispatch(ReadingcubiculumEvent.SetCouches(6))
        h.dispatch(ReadingcubiculumEvent.SetWindows(0))
        h.dispatch(ReadingcubiculumEvent.SetWindows(0))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["stuffyCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingcubiculumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingcubiculumHost()
        h.dispatch(ReadingcubiculumEvent.SetCouches(2))
        h.dispatch(ReadingcubiculumEvent.SetWindows(2))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设榻位 1、窗洞未设取 0，私密 = (4−1)/3×0.6 + (4−0)/4×0.4 = 1.0，不判闷气。
    @Test
    fun `couches only blends zero window part`() {
        val h = ReadingcubiculumHost()
        h.dispatch(ReadingcubiculumEvent.SetCouches(1))
        assertEquals(1f, h.state.privacy, 1e-4f)
        assertFalse(h.state.stuffy)
    }

    @Test
    fun `repeated couches event does not re-count stuffy`() {
        val h = ReadingcubiculumHost()
        h.dispatch(ReadingcubiculumEvent.SetCouches(2))
        h.dispatch(ReadingcubiculumEvent.SetWindows(0))
        assertTrue(h.state.stuffy)
        assertEquals(1, h.stats.stuffyCount)
        h.dispatch(ReadingcubiculumEvent.SetCouches(3))
        assertTrue(h.state.stuffy)
        assertEquals(1, h.stats.stuffyCount)
    }
}
