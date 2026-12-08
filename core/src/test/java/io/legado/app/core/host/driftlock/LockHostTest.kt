package io.legado.app.core.host.driftlock

import io.legado.app.core.host.driftlock.LockEvent
import io.legado.app.core.host.driftlock.LockHost
import io.legado.app.core.host.driftlock.LockStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锁定判定单测：正例（开锁 / 锁定归零步长与帧数）/ 边界（零位移、对角、负分量、钳制）/
 * 非法（Invalid 通道落 Failed）三类齐，断言均为具体值。
 */
class LockHostTest {

    private fun host() = LockHost()

    @Test
    fun `unlocked displacement allows drift with zero step`() {
        val h = host()
        h.dispatch(LockEvent.Toggle(10, 5, locked = false, nowMs = 1000L))
        assertEquals(LockStage.Ready, h.stage)
        assertTrue(h.state.driftAllowed)
        assertEquals(0, h.state.stepX)
        assertEquals(0, h.state.stepY)
        assertEquals(0, h.state.recoverFrames)
    }

    @Test
    fun `locked zero displacement is empty state`() {
        val h = host()
        h.dispatch(LockEvent.Toggle(0, 0, locked = true, nowMs = 1000L))
        assertEquals(LockStage.Empty, h.stage)
        assertFalse(h.state.driftAllowed)
        assertEquals(0, h.state.stepX)
        assertEquals(0, h.state.recoverFrames)
    }

    @Test
    fun `locked short displacement zeroes in one frame`() {
        val h = host()
        h.dispatch(LockEvent.Toggle(8, 0, locked = true, nowMs = 1000L))
        assertEquals(LockStage.Ready, h.stage)
        assertEquals(8, h.state.stepX)
        assertEquals(1, h.state.recoverFrames)
        assertFalse(h.state.driftAllowed)
    }

    @Test
    fun `locked sixteen displacement needs two frames`() {
        val h = host()
        h.dispatch(LockEvent.Toggle(16, 0, locked = true, nowMs = 1000L))
        assertEquals(8, h.state.stepX)
        assertEquals(2, h.state.recoverFrames)
    }

    @Test
    fun `locked ten displacement rounds frames up`() {
        val h = host()
        h.dispatch(LockEvent.Toggle(10, 0, locked = true, nowMs = 1000L))
        assertEquals(8, h.state.stepX)
        assertEquals(2, h.state.recoverFrames)
    }

    @Test
    fun `locked diagonal distance shares frame budget`() {
        val h = host()
        h.dispatch(LockEvent.Toggle(8, 8, locked = true, nowMs = 1000L))
        assertEquals(16, h.state.lockedAbs)
        assertEquals(2, h.state.recoverFrames)
    }

    @Test
    fun `locked negative displacement step points back to zero`() {
        val h = host()
        h.dispatch(LockEvent.Toggle(-10, 0, locked = true, nowMs = 1000L))
        assertEquals(-8, h.state.stepX)
        assertEquals(2, h.state.recoverFrames)
    }

    @Test
    fun `unlock after locked restores drift allowance`() {
        val h = host()
        h.dispatch(LockEvent.Toggle(10, 0, locked = true, nowMs = 1000L))
        h.dispatch(LockEvent.Toggle(10, 0, locked = false, nowMs = 1000L))
        assertTrue(h.state.driftAllowed)
        assertEquals(0, h.state.stepX)
        assertEquals(1, h.stats.unlockCount)
    }

    @Test
    fun `reset returns empty sentinel`() {
        val h = host()
        h.dispatch(LockEvent.Toggle(10, 10, locked = true, nowMs = 1000L))
        h.dispatch(LockEvent.Reset)
        assertEquals(LockStage.Empty, h.stage)
        assertTrue(h.state.driftAllowed)
        assertEquals(0, h.state.recoverFrames)
    }

    @Test
    fun `over limit displacement clamped and degraded`() {
        val h = host()
        h.dispatch(LockEvent.Toggle(200_000, 0, locked = true, nowMs = 1000L))
        assertEquals(LockStage.Degraded, h.stage)
        assertEquals(100_000, h.state.dx)
        assertEquals(8, h.state.stepX)
    }

    @Test
    fun `位移恰在上限十万不钳制记纯态`() {
        // 钳制式 `> DISP_LIMIT` 才钳；100_000 等值不越界，clamped=false，落 Ready/PLAIN。
        val h = host()
        h.dispatch(LockEvent.Toggle(100_000, 0, locked = true, nowMs = 1000L))
        assertEquals(LockStage.Ready, h.stage)
        assertEquals(LockVerdict.PLAIN, h.lastMark)
        assertEquals(100_000, h.state.dx)
    }

    @Test
    fun `位移恰在下限负十万不钳制记纯态`() {
        // 负向钳制 `< -DISP_LIMIT` 才钳；-100_000 等值不越界，落 Ready/PLAIN。
        val h = host()
        h.dispatch(LockEvent.Toggle(-100_000, 0, locked = true, nowMs = 1000L))
        assertEquals(LockStage.Ready, h.stage)
        assertEquals(LockVerdict.PLAIN, h.lastMark)
        assertEquals(-100_000, h.state.dx)
    }

    @Test
    fun `刚超上限十万零一钳制到量程`() {
        // 100_001 > 100_000 钳到 100_000，clamped=true，落 Degraded/CLAMPED。
        val h = host()
        h.dispatch(LockEvent.Toggle(100_001, 0, locked = true, nowMs = 1000L))
        assertEquals(LockStage.Degraded, h.stage)
        assertEquals(LockVerdict.CLAMPED, h.lastMark)
        assertEquals(100_000, h.state.dx)
    }

    @Test
    fun `刚超下限负十万零一钳制到量程`() {
        // -100_001 < -100_000 钳到 -100_000，clamped=true，落 Degraded/CLAMPED。
        val h = host()
        h.dispatch(LockEvent.Toggle(-100_001, 0, locked = true, nowMs = 1000L))
        assertEquals(LockStage.Degraded, h.stage)
        assertEquals(LockVerdict.CLAMPED, h.lastMark)
        assertEquals(-100_000, h.state.dx)
    }

    @Test
    fun `locked state blocks drift`() {
        val h = host()
        h.dispatch(LockEvent.Toggle(5, 5, locked = true, nowMs = 1000L))
        assertFalse(h.state.driftAllowed)
        assertEquals(10, h.state.lockedAbs)
    }

    @Test
    fun `stats count blocked lock and recovered frames`() {
        val h = host()
        h.dispatch(LockEvent.Toggle(16, 0, locked = true, nowMs = 1000L))
        assertEquals(1, h.stats.blockedCount)
        assertEquals(1, h.stats.lockCount)
        assertEquals(2, h.stats.recoveredFramesTotal)
    }

    @Test
    fun `unlocked reports zero recover frames`() {
        val h = host()
        h.dispatch(LockEvent.Toggle(4, 4, locked = false, nowMs = 1000L))
        assertEquals(0, h.state.recoverFrames)
        assertEquals(0, h.state.stepY)
    }

    @Test
    fun `peak locked abs records longest displacement`() {
        val h = host()
        h.dispatch(LockEvent.Toggle(8, 8, locked = true, nowMs = 1000L))
        h.dispatch(LockEvent.Toggle(20, 0, locked = true, nowMs = 1000L))
        assertEquals(20, h.stats.peakLockedAbs)
    }

    @Test
    fun `mixed sign diagonal distance and steps`() {
        val h = host()
        h.dispatch(LockEvent.Toggle(-8, 8, locked = true, nowMs = 1000L))
        assertEquals(-8, h.state.stepX)
        assertEquals(8, h.state.stepY)
        assertEquals(16, h.state.lockedAbs)
        assertEquals(2, h.state.recoverFrames)
    }

    @Test
    fun `invalid event enters failed state`() {
        val h = host()
        h.dispatch(LockEvent.Invalid(reason = "bad lock config", nowMs = 1000L))
        assertEquals(LockStage.Failed, h.stage)
        assertEquals("bad lock config", h.reason)
        assertFalse(h.state.driftAllowed)
        assertEquals(1, h.stats.failedCount)
    }
}
