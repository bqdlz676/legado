package io.legado.app.audio.drive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [DriveModeController] 快照与动作转发纯 JVM 验收。 */
class DriveModeControllerTest {

    @Test
    fun `进入驾驶态快照进度并遮罩书名`() {
        val controller = DriveModeController()
        assertTrue(controller.enter(12_000L))
        val snap = controller.snapshot()
        assertEquals(true, snap.active)
        assertEquals(12_000L, snap.positionMs)
        assertEquals("隐私遮罩中，退出恢复", snap.maskedTitle)
    }

    @Test
    fun `快退钳零快进累加`() {
        val controller = DriveModeController()
        controller.enter(10_000L)
        assertEquals(0L, controller.seekBack15())
        assertEquals(30_000L, controller.seekForward30())
    }

    @Test
    fun `倍速循环转发内核档位`() {
        val controller = DriveModeController()
        controller.enter(0L)
        assertEquals(1.25f, controller.cycleSpeed(), 1e-6f)
        assertEquals(1.5f, controller.cycleSpeed(), 1e-6f)
        assertEquals(2f, controller.cycleSpeed(), 1e-6f)
        assertEquals(0.8f, controller.cycleSpeed(), 1e-6f)
    }

    @Test
    fun `退出确认恢复进度，取消留在驾驶态`() {
        val controller = DriveModeController()
        controller.enter(9_000L)
        controller.exitRequest()
        assertTrue(controller.exitCancel())
        assertEquals(DrivePhase.DRIVING, controller.phase)
        controller.exitRequest()
        val restored = controller.exitConfirm()
        assertEquals(9_000L, restored)
        assertFalse(controller.snapshot().active)
    }

    @Test
    fun `遮罩渲染失败置纯色兜底标记`() {
        val controller = DriveModeController()
        controller.enter(0L)
        controller.markMaskRenderFailed()
        assertEquals(true, controller.snapshot().maskFallback)
    }
}
