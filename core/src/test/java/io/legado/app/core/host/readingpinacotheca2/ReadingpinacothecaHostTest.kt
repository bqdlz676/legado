package io.legado.app.core.host.readingpinacotheca2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 画廊状态机单测：逐条对照派单判据，浮点断言用 1e-6f 容差，期望在左；改坏行为即变红。
 */
class ReadingpinacothecaHostTest {

    private fun host() = ReadingpinacothecaHost(PinacothecaSpec(4, 0.3f))

    @Test
    fun `判据1 展墙数0抛IllegalArgumentException`() {
        var thrown = false
        try {
            PinacothecaSpec(0, 0.3f)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据1 展墙数41抛IllegalArgumentException`() {
        var thrown = false
        try {
            PinacothecaSpec(41, 0.3f)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据1 边界1与40合法`() {
        assertEquals(1, PinacothecaSpec(1, 0.3f).wallCount)
        assertEquals(40, PinacothecaSpec(40, 0.3f).wallCount)
    }

    @Test
    fun `判据2 照度小于0抛IllegalArgumentException`() {
        var thrown = false
        try {
            PinacothecaSpec(4, -0.1f)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据2 照度大于1抛IllegalArgumentException`() {
        var thrown = false
        try {
            PinacothecaSpec(4, 1.1f)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据2 边界0f与1f合法`() {
        assertEquals(0f, PinacothecaSpec(4, 0f).lightLevel, 1e-6f)
        assertEquals(1f, PinacothecaSpec(4, 1f).lightLevel, 1e-6f)
    }

    @Test
    fun `判据3 挂画数封顶展墙数`() {
        val h = ReadingpinacothecaHost(PinacothecaSpec(3, 0.3f))
        repeat(5) { h.dispatch(ReadingpinacothecaEvent.Hang) }
        assertEquals(3, h.state.hung)
        assertTrue(h.state.hung <= h.state.spec.wallCount)
    }

    @Test
    fun `判据3 挂画数落地0`() {
        val h = host()
        h.dispatch(ReadingpinacothecaEvent.Hang)
        h.dispatch(ReadingpinacothecaEvent.Unhang)
        h.dispatch(ReadingpinacothecaEvent.Unhang)
        assertEquals(0, h.state.hung)
        assertTrue(h.state.hung >= 0)
    }

    @Test
    fun `判据4 挂满转入Full`() {
        val h = ReadingpinacothecaHost(PinacothecaSpec(3, 0.3f))
        repeat(3) { h.dispatch(ReadingpinacothecaEvent.Hang) }
        assertEquals(ReadingpinacothecaStage.Full, h.state.stage)
        assertTrue(h.state.hung >= h.state.spec.wallCount)
    }

    @Test
    fun `判据4 空墙为Bare中间为Hanging`() {
        val h = host()
        assertEquals(ReadingpinacothecaStage.Bare, h.state.stage)
        h.dispatch(ReadingpinacothecaEvent.Hang)
        assertEquals(ReadingpinacothecaStage.Hanging, h.state.stage)
    }

    @Test
    fun `判据5 满墙再挂与空墙再摘均幂等`() {
        val h = ReadingpinacothecaHost(PinacothecaSpec(2, 0.3f))
        h.dispatch(ReadingpinacothecaEvent.Hang)
        h.dispatch(ReadingpinacothecaEvent.Hang)
        h.dispatch(ReadingpinacothecaEvent.Hang)
        assertEquals(2, h.state.hung)
        h.dispatch(ReadingpinacothecaEvent.Unhang)
        h.dispatch(ReadingpinacothecaEvent.Unhang)
        h.dispatch(ReadingpinacothecaEvent.Unhang)
        assertEquals(0, h.state.hung)
        assertTrue(h.stats.idempotentCount >= 2)
    }

    @Test
    fun `判据5 同照度重复下发幂等不改状态`() {
        val h = host()
        val before = h.state
        h.dispatch(ReadingpinacothecaEvent.SetLight(0.3f))
        assertEquals(before, h.state)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `判据6 四态穷尽BareHangingFullClosed`() {
        val h = host()
        assertEquals(ReadingpinacothecaStage.Bare, h.state.stage)
        h.dispatch(ReadingpinacothecaEvent.Hang)
        assertEquals(ReadingpinacothecaStage.Hanging, h.state.stage)
        repeat(3) { h.dispatch(ReadingpinacothecaEvent.Hang) }
        assertEquals(ReadingpinacothecaStage.Full, h.state.stage)
        h.dispatch(ReadingpinacothecaEvent.Reset)
        assertEquals(ReadingpinacothecaStage.Closed, h.state.stage)
    }

    @Test
    fun `设照度更新辉光`() {
        val h = host()
        h.dispatch(ReadingpinacothecaEvent.SetLight(0.8f))
        assertEquals(0.8f, h.state.glow, 1e-6f)
    }

    @Test
    fun `复位后闭馆挂画归零辉光归零`() {
        val h = host()
        h.dispatch(ReadingpinacothecaEvent.Hang)
        h.dispatch(ReadingpinacothecaEvent.Reset)
        assertEquals(0, h.state.hung)
        assertEquals(0f, h.state.glow, 1e-6f)
        assertEquals(ReadingpinacothecaStage.Closed, h.state.stage)
    }

    @Test
    fun `快照与当前状态一致`() {
        val h = host()
        h.dispatch(ReadingpinacothecaEvent.Hang)
        assertEquals(h.state, h.snapshot())
    }

    // 主路径：挂画 + 设照度两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = host()
        h.dispatch(ReadingpinacothecaEvent.Hang)
        h.dispatch(ReadingpinacothecaEvent.SetLight(0.8f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：挂 1 幅后摘画，挂画数落地 0，状态由 Hanging 回落 Bare。
    @Test
    fun `unhanging last picture returns gallery to bare`() {
        val h = host()
        h.dispatch(ReadingpinacothecaEvent.Hang)
        assertEquals(ReadingpinacothecaStage.Hanging, h.state.stage)
        h.dispatch(ReadingpinacothecaEvent.Unhang)
        assertEquals(0, h.state.hung)
        assertEquals(ReadingpinacothecaStage.Bare, h.state.stage)
    }
}
