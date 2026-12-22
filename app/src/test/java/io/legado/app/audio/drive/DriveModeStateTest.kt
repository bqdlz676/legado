package io.legado.app.audio.drive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [DriveModeState] 驾驶模式纯 JVM 验收。 */
class DriveModeStateTest {

    @Test
    fun `进入驾驶态快照进度，遮罩书名`() {
        val state = DriveModeState()
        assertTrue(state.enter(12_000L))
        assertEquals(DrivePhase.DRIVING, state.phase)
        assertEquals(12_000L, state.positionMs)
        assertTrue(state.masked)
        assertEquals("隐私遮罩中，退出恢复", state.maskedTitle)
    }

    @Test
    fun `快退 15 快进 30 钳制不下溢`() {
        val state = DriveModeState()
        state.enter(10_000L)
        assertEquals(0L, state.seekBack15())
        assertEquals(30_000L, state.seekForward30())
    }

    @Test
    fun `倍速循环`() {
        val state = DriveModeState()
        state.enter(0L)
        assertEquals(1f, state.speed)
        assertEquals(1.25f, state.cycleSpeed())
        assertEquals(1.5f, state.cycleSpeed())
        assertEquals(2f, state.cycleSpeed())
        assertEquals(0.8f, state.cycleSpeed())
    }

    @Test
    fun `退出需确认，取消留在驾驶态`() {
        val state = DriveModeState()
        state.enter(9_000L)
        assertTrue(state.exitRequest())
        assertEquals(DrivePhase.EXIT_CONFIRM, state.phase)
        assertTrue(state.exitCancel())
        assertEquals(DrivePhase.DRIVING, state.phase)
        state.exitRequest()
        val restored = state.exitConfirm()
        assertEquals(9_000L, restored)
        assertEquals(DrivePhase.EXIT, state.phase)
        assertFalse(state.masked)
        assertEquals("", state.maskedTitle)
    }

    @Test
    fun `退出前进度不丢，遮罩解除后恢复`() {
        val state = DriveModeState()
        state.enter(5_000L)
        state.seekForward30()
        state.exitRequest()
        val restored = state.exitConfirm()
        assertEquals(5_000L, restored)
    }

    @Test
    fun `遮罩渲染失败落纯色兜底`() {
        val state = DriveModeState()
        state.markMaskRenderFailed()
        assertTrue(state.maskRenderFallback)
    }

    @Test
    fun `播放暂停仅驾驶 / 确认态可切`() {
        val state = DriveModeState()
        assertFalse(state.togglePlay())
        state.enter(0L)
        assertTrue(state.togglePlay())
        assertTrue(state.playing)
    }
}
