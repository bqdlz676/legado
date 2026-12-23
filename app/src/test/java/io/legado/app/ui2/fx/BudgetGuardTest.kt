package io.legado.app.ui2.fx

import io.legado.app.ui2.fx.budget.BudgetGuard
import io.legado.app.ui2.fx.budget.FrameBudget
import io.legado.app.ui2.fx.budget.FrameClock
import io.legado.app.ui2.skin.model.SkinMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetGuardTest {

    private class FakeClock(var now: Long) : FrameClock {
        override fun nowMs(): Long = now
    }

    private fun motion(
        budget: Int = 64,
        lowBudget: Int = 24,
        reduced: Boolean = false,
    ) = SkinMotion(
        springStiffness = 300f,
        springDamping = 0.7f,
        durationShort = 150,
        durationMedium = 250,
        durationLong = 400,
        particleBudget = budget,
        particleBudgetLowEnd = lowBudget,
        blurBudgetLowEnd = false,
        reduced = reduced,
    )

    private fun guard(clock: FakeClock = FakeClock(0), motion: SkinMotion = motion()) =
        BudgetGuard(FrameBudget(), motion, clock)

    @Test
    fun `three consecutive over frames downgrade to low budget`() {
        val g = guard()
        repeat(3) { g.onFrame(30f) }
        assertEquals(24, g.allowance())
    }

    @Test
    fun `two over frames do not downgrade`() {
        val g = guard()
        repeat(2) { g.onFrame(30f) }
        assertEquals(64, g.allowance())
    }

    @Test
    fun `recovery after two seconds restores full budget`() {
        val clock = FakeClock(0)
        val g = guard(clock)
        repeat(3) { g.onFrame(30f) }
        clock.now = 2001L
        assertEquals(64, g.allowance())
    }

    @Test
    fun `allowance is never zero`() {
        val healthy = guard()
        assertTrue(healthy.allowance() > 0)
        repeat(3) { healthy.onFrame(30f) }
        assertTrue(healthy.allowance() > 0)
    }

    @Test
    fun `fake clock drives time without real sleep`() {
        val clock = FakeClock(1000L)
        val g = guard(clock)
        g.onFrame(10f)
        clock.now = 1500L
        g.onFrame(10f)
        assertTrue(clock.nowMs() == 1500L)
    }

    @Test
    fun `ok frames reset the over streak`() {
        val g = guard()
        g.onFrame(30f)
        g.onFrame(30f)
        g.onFrame(10f)
        g.onFrame(30f)
        g.onFrame(30f)
        assertEquals(64, g.allowance())
    }

    @Test
    fun `downgrade holds before two seconds elapse`() {
        val clock = FakeClock(0)
        val g = guard(clock)
        repeat(3) { g.onFrame(30f) }
        clock.now = 1000L
        assertEquals(24, g.allowance())
    }

    @Test
    fun `healthy guard returns full budget`() {
        val g = guard()
        g.onFrame(10f)
        assertEquals(64, g.allowance())
    }

    @Test
    fun `downgraded guard returns low budget`() {
        val g = guard()
        repeat(3) { g.onFrame(30f) }
        assertEquals(24, g.allowance())
    }

    @Test
    fun `empty window average is zero`() {
        val g = guard()
        assertEquals(0f, g.averageFrameMs(), 0f)
    }

    @Test
    fun `tight frames do not extend over streak`() {
        val g = guard()
        g.onFrame(30f)
        g.onFrame(30f)
        g.onFrame(20f)
        g.onFrame(30f)
        g.onFrame(30f)
        assertEquals(64, g.allowance())
    }

    @Test
    fun `negative frame time is treated as ok`() {
        val g = guard()
        g.onFrame(-1f)
        assertEquals(64, g.allowance())
    }

    @Test
    fun `low budget clamped below full budget`() {
        val g = guard(motion = motion(budget = 10, lowBudget = 40))
        assertTrue(g.allowance() <= 10)
    }
}
