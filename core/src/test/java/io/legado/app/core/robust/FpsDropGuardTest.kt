package io.legado.app.core.robust

import io.legado.app.core.robust.FpsDropGuard.Level
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 帧率守卫：三档升降各自可验，且单帧抖动不引起跳变。
 * 为什么验「抖动不跳变」：真机上 GC 与调度会偶发掉一帧，若一帧就降档，界面会在两档间闪，
 * 那比一直低档更难看。
 */
class FpsDropGuardTest {

    @Test
    fun `连续三帧超预算进 L1`() {
        val guard = FpsDropGuard()
        assertEquals(Level.L0, guard.onFrame(20f))
        assertEquals(Level.L0, guard.onFrame(20f))
        assertEquals(Level.L1, guard.onFrame(20f))
    }

    @Test
    fun `连续六帧超预算进 L2`() {
        val guard = FpsDropGuard()
        repeat(5) { guard.onFrame(30f) }
        assertEquals(Level.L2, guard.onFrame(30f))
    }

    @Test
    fun `单帧超预算不降档`() {
        val guard = FpsDropGuard()
        guard.onFrame(40f)
        guard.onFrame(8f)
        guard.onFrame(40f)
        assertEquals(Level.L0, guard.level)
    }

    @Test
    fun `从 L1 连续五帧达标回落 L0`() {
        val guard = FpsDropGuard()
        repeat(3) { guard.onFrame(20f) }
        assertEquals(Level.L1, guard.level)
        repeat(5) { guard.onFrame(8f) }
        assertEquals(Level.L0, guard.level)
    }

    @Test
    fun `从 L2 逐级回落不直接跳 L0`() {
        val guard = FpsDropGuard()
        repeat(6) { guard.onFrame(30f) }
        assertEquals(Level.L2, guard.level)
        repeat(3) { guard.onFrame(8f) }
        assertEquals(Level.L1, guard.level) // 先回 L1 观察，防锯齿
        repeat(5) { guard.onFrame(8f) }
        assertEquals(Level.L0, guard.level)
    }

    @Test
    fun `换场景 reset 回 L0`() {
        val guard = FpsDropGuard()
        repeat(6) { guard.onFrame(30f) }
        guard.reset()
        assertEquals(Level.L0, guard.level)
    }
}
