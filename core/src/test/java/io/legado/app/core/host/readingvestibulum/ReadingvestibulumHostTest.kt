package io.legado.app.core.host.readingvestibulum

import io.legado.app.core.host.readingvestibulum.ReadingvestibulumEvent
import io.legado.app.core.host.readingvestibulum.ReadingvestibulumHost
import io.legado.app.core.host.readingvestibulum.ReadingvestibulumMark
import io.legado.app.core.host.readingvestibulum.ReadingvestibulumStage
import io.legado.app.core.host.readingvestibulum.ReadingvestibulumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读前厅状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingvestibulumHostTest {

    @Test
    fun `fresh host starts empty with zero buffer and no draft`() {
        val h = ReadingvestibulumHost()
        assertEquals(ReadingvestibulumStage.Empty, h.stage)
        assertEquals(0f, h.state.buffer, 1e-4f)
        assertFalse(h.state.draft)
    }

    @Test
    fun `half wide door and one screen land ready without draft`() {
        val h = ReadingvestibulumHost()
        h.dispatch(ReadingvestibulumEvent.SetDoor(1800))
        h.dispatch(ReadingvestibulumEvent.SetScreens(1))
        // 1800/3600×0.4 + 1/3×0.6 = 0.2 + 0.2 = 0.4，不穿堂风。
        assertEquals(0.4f, h.state.buffer, 1e-4f)
        assertFalse(h.state.draft)
        assertEquals(ReadingvestibulumStage.Ready, h.stage)
    }

    @Test
    fun `door below six hundred clamps to six hundred`() {
        val h = ReadingvestibulumHost()
        h.dispatch(ReadingvestibulumEvent.SetDoor(100))
        assertEquals(600, h.state.spec.doorWidthMm)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingvestibulumMark.CLAMPED, h.lastMark)
        assertEquals(ReadingvestibulumStage.Degraded, h.stage)
    }

    @Test
    fun `door above thirty six hundred clamps to thirty six hundred`() {
        val h = ReadingvestibulumHost()
        h.dispatch(ReadingvestibulumEvent.SetDoor(4000))
        assertEquals(3600, h.state.spec.doorWidthMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `screens below zero clamps to zero`() {
        val h = ReadingvestibulumHost()
        h.dispatch(ReadingvestibulumEvent.SetDoor(1800))
        h.dispatch(ReadingvestibulumEvent.SetScreens(-1))
        assertEquals(0, h.state.spec.screenCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingvestibulumMark.CLAMPED, h.lastMark)
        assertTrue(h.state.draft)
    }

    @Test
    fun `screens above three clamps to three`() {
        val h = ReadingvestibulumHost()
        h.dispatch(ReadingvestibulumEvent.SetDoor(1800))
        h.dispatch(ReadingvestibulumEvent.SetScreens(5))
        assertEquals(3, h.state.spec.screenCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `zero screens is flagged draft`() {
        val h = ReadingvestibulumHost()
        h.dispatch(ReadingvestibulumEvent.SetDoor(1800))
        h.dispatch(ReadingvestibulumEvent.SetScreens(0))
        assertTrue(h.state.draft)
        assertEquals(1, h.stats.draftCount)
        assertEquals(ReadingvestibulumMark.DRAFT, h.lastMark)
        assertEquals(ReadingvestibulumStage.Degraded, h.stage)
    }

    @Test
    fun `one screen is not draft`() {
        val h = ReadingvestibulumHost()
        h.dispatch(ReadingvestibulumEvent.SetDoor(1800))
        h.dispatch(ReadingvestibulumEvent.SetScreens(1))
        // 0.2 + 1/3×0.6 = 0.4，等于 0 才判穿堂风。
        assertEquals(0.4f, h.state.buffer, 1e-4f)
        assertFalse(h.state.draft)
        assertEquals(0, h.stats.draftCount)
    }

    @Test
    fun `repeating same door is idempotent`() {
        val h = ReadingvestibulumHost()
        h.dispatch(ReadingvestibulumEvent.SetDoor(1800))
        h.dispatch(ReadingvestibulumEvent.SetScreens(1))
        h.dispatch(ReadingvestibulumEvent.SetDoor(1800))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingvestibulumMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeating same screens is idempotent`() {
        val h = ReadingvestibulumHost()
        h.dispatch(ReadingvestibulumEvent.SetDoor(1800))
        h.dispatch(ReadingvestibulumEvent.SetScreens(1))
        h.dispatch(ReadingvestibulumEvent.SetScreens(1))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingvestibulumMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `screens before door stays empty and rejected`() {
        val h = ReadingvestibulumHost()
        h.dispatch(ReadingvestibulumEvent.SetScreens(1))
        assertEquals(ReadingvestibulumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingvestibulumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingvestibulumHost()
        h.dispatch(ReadingvestibulumEvent.SetDoor(1800))
        h.dispatch(ReadingvestibulumEvent.SetScreens(1))
        h.dispatch(ReadingvestibulumEvent.Reset)
        assertEquals(ReadingvestibulumStage.Empty, h.stage)
        assertEquals(0f, h.state.buffer, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingvestibulumHost()
        h.dispatch(ReadingvestibulumEvent.SetDoor(4000))
        h.dispatch(ReadingvestibulumEvent.SetDoor(1800))
        assertEquals(ReadingvestibulumStage.Degraded, h.stage)
    }

    @Test
    fun `buffer saturates at one for widest door and three screens`() {
        val h = ReadingvestibulumHost()
        h.dispatch(ReadingvestibulumEvent.SetDoor(3600))
        h.dispatch(ReadingvestibulumEvent.SetScreens(3))
        assertEquals(1f, h.state.buffer, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingvestibulumHost()
        h.dispatch(ReadingvestibulumEvent.SetDoor(4000))
        h.dispatch(ReadingvestibulumEvent.SetScreens(0))
        h.dispatch(ReadingvestibulumEvent.SetScreens(0))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["draftCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingvestibulumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：成对合规输入各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted pair`() {
        val h = ReadingvestibulumHost()
        h.dispatch(ReadingvestibulumEvent.SetDoor(1800))
        h.dispatch(ReadingvestibulumEvent.SetScreens(1))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位门洞 1800、影壁未设取 0，缓冲 = 1800/3600×0.4 + 0/3×0.6 = 0.2；影壁未设前不判穿堂风。
    @Test
    fun `door only blends zero screen part`() {
        val h = ReadingvestibulumHost()
        h.dispatch(ReadingvestibulumEvent.SetDoor(1800))
        assertEquals(0.2f, h.state.buffer, 1e-4f)
        assertFalse(h.state.draft)
    }

    @Test
    fun `later door event keeps draft count without double count`() {
        val h = ReadingvestibulumHost()
        h.dispatch(ReadingvestibulumEvent.SetDoor(1800))
        h.dispatch(ReadingvestibulumEvent.SetScreens(0))
        assertTrue(h.state.draft)
        h.dispatch(ReadingvestibulumEvent.SetDoor(1200))
        assertTrue(h.state.draft)
        assertEquals(1, h.stats.draftCount)
    }
}
