package io.legado.app.core.host.lockstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 环序排布单测：正例（环数不逾五道）/ 边界（恰抵五道、大值偏移、末环偏移）/
 * 非法（负值、环数为零、环宽为零）三类齐，断言均为具体值。
 */
class LockstepHostTest {

    private fun host() = LockstepHost()

    private fun model(ringCount: Int, ringWidth: Int) =
        LockstepModel(ringCount, ringWidth, 1700000000000L)

    @Test
    fun `ready three rings lay integer multiples apart`() {
        val state = host().resolve(model(3, 20))
        assertTrue(state is LockstepState.Ready)
        val stats = (state as LockstepState.Ready).stats
        assertFalse(stats.needsLimit)
        assertEquals(60, stats.totalWidth)
        assertEquals(listOf(0, 20, 40), stats.offsets)
        assertEquals(3, stats.maxRings)
    }

    @Test
    fun `ready five rings sit at the limit`() {
        val state = host().resolve(model(5, 12))
        val stats = (state as LockstepState.Ready).stats
        assertFalse(stats.needsLimit)
        assertEquals(60, stats.totalWidth)
        assertEquals(listOf(0, 12, 24, 36, 48), stats.offsets)
        assertEquals(5, stats.maxRings)
    }

    @Test
    fun `ready single ring starts at zero`() {
        val state = host().resolve(model(1, 30))
        val stats = (state as LockstepState.Ready).stats
        assertFalse(stats.needsLimit)
        assertEquals(30, stats.totalWidth)
        assertEquals(listOf(0), stats.offsets)
        assertEquals(1, stats.maxRings)
    }

    @Test
    fun `ready two rings split the board`() {
        val state = host().resolve(model(2, 15))
        val stats = (state as LockstepState.Ready).stats
        assertEquals(30, stats.totalWidth)
        assertEquals(listOf(0, 15), stats.offsets)
        assertEquals(2, stats.maxRings)
    }

    @Test
    fun `ready four rings odd width offsets`() {
        val state = host().resolve(model(4, 13))
        val stats = (state as LockstepState.Ready).stats
        assertEquals(52, stats.totalWidth)
        assertEquals(listOf(0, 13, 26, 39), stats.offsets)
        assertEquals(4, stats.maxRings)
    }

    @Test
    fun `degraded six rings exceed the five ring cap`() {
        val state = host().resolve(model(6, 10))
        assertTrue(state is LockstepState.Degraded)
        val stats = (state as LockstepState.Degraded).stats
        assertTrue(stats.needsLimit)
        assertEquals(60, stats.totalWidth)
        assertEquals(listOf(0, 10, 20, 30, 40, 50), stats.offsets)
        assertEquals(5, stats.maxRings)
    }

    @Test
    fun `degraded seven rings last offset stays multiple`() {
        val state = host().resolve(model(7, 8))
        val stats = (state as LockstepState.Degraded).stats
        assertTrue(stats.needsLimit)
        assertEquals(56, stats.totalWidth)
        assertEquals(48, stats.offsets[6])
        assertEquals(5, stats.maxRings)
    }

    @Test
    fun `degraded ten rings clamp suggestion to five`() {
        val state = host().resolve(model(10, 5))
        val stats = (state as LockstepState.Degraded).stats
        assertEquals(50, stats.totalWidth)
        assertEquals(45, stats.offsets[9])
        assertEquals(5, stats.maxRings)
    }

    @Test
    fun `empty when ring count is zero`() {
        val state = host().resolve(model(0, 20))
        assertTrue(state is LockstepState.Empty)
    }

    @Test
    fun `empty when ring width is zero`() {
        val state = host().resolve(model(4, 0))
        assertTrue(state is LockstepState.Empty)
    }

    @Test
    fun `failed when ring count is negative`() {
        val state = host().resolve(model(-1, 20))
        assertTrue(state is LockstepState.Failed)
    }

    @Test
    fun `failed when ring width is negative`() {
        val state = host().resolve(model(3, -5))
        assertTrue(state is LockstepState.Failed)
    }

    @Test
    fun `failed negative count beats zero width`() {
        val state = host().resolve(model(-2, 0))
        assertTrue(state is LockstepState.Failed)
    }

    @Test
    fun `boundary five rings one pixel wide`() {
        val state = host().resolve(model(5, 1))
        val stats = (state as LockstepState.Ready).stats
        assertFalse(stats.needsLimit)
        assertEquals(5, stats.totalWidth)
        assertEquals(listOf(0, 1, 2, 3, 4), stats.offsets)
        assertEquals(5, stats.maxRings)
    }

    @Test
    fun `boundary large rings keep tenth offset`() {
        val state = host().resolve(model(50, 1000))
        // ringCount=50 > 5 逾五道上限，主件落 Degraded（LockstepHost.kt L42-48，KDoc①），旧期望 Ready 与主件口径不符。
        val stats = (state as LockstepState.Degraded).stats
        assertEquals(50000, stats.totalWidth)
        assertEquals(10000, stats.offsets[10])
        assertEquals(5, stats.maxRings)
    }

    @Test
    fun `boundary six rings last offset thirty five`() {
        val state = host().resolve(model(6, 7))
        val stats = (state as LockstepState.Degraded).stats
        assertEquals(42, stats.totalWidth)
        assertEquals(35, stats.offsets[5])
        assertEquals(5, stats.maxRings)
    }

    @Test
    fun `ready three rings width twenty five`() {
        val state = host().resolve(model(3, 25))
        val stats = (state as LockstepState.Ready).stats
        assertFalse(stats.needsLimit)
        assertEquals(75, stats.totalWidth)
        assertEquals(listOf(0, 25, 50), stats.offsets)
        assertEquals(3, stats.maxRings)
    }

    @Test
    fun `ready four rings width twenty`() {
        val state = host().resolve(model(4, 20))
        val stats = (state as LockstepState.Ready).stats
        assertEquals(80, stats.totalWidth)
        assertEquals(listOf(0, 20, 40, 60), stats.offsets)
        assertEquals(4, stats.maxRings)
    }

    @Test
    fun `ready two rings width forty`() {
        val state = host().resolve(model(2, 40))
        val stats = (state as LockstepState.Ready).stats
        assertEquals(80, stats.totalWidth)
        assertEquals(listOf(0, 40), stats.offsets)
        assertEquals(2, stats.maxRings)
    }

    @Test
    fun `ready five rings width nine`() {
        val state = host().resolve(model(5, 9))
        val stats = (state as LockstepState.Ready).stats
        assertEquals(45, stats.totalWidth)
        assertEquals(listOf(0, 9, 18, 27, 36), stats.offsets)
        assertEquals(5, stats.maxRings)
    }

    @Test
    fun `degraded eight rings last offset forty two`() {
        val state = host().resolve(model(8, 6))
        val stats = (state as LockstepState.Degraded).stats
        assertTrue(stats.needsLimit)
        assertEquals(48, stats.totalWidth)
        assertEquals(42, stats.offsets[7])
        assertEquals(5, stats.maxRings)
    }

    @Test
    fun `degraded six rings width twelve`() {
        val state = host().resolve(model(6, 12))
        val stats = (state as LockstepState.Degraded).stats
        assertEquals(72, stats.totalWidth)
        assertEquals(60, stats.offsets[5])
        assertEquals(5, stats.maxRings)
    }

    @Test
    fun `ready three rings width thirty three`() {
        val state = host().resolve(model(3, 33))
        val stats = (state as LockstepState.Ready).stats
        assertEquals(99, stats.totalWidth)
        assertEquals(listOf(0, 33, 66), stats.offsets)
        assertEquals(3, stats.maxRings)
    }

    @Test
    fun `degraded nine rings last offset thirty two`() {
        val state = host().resolve(model(9, 4))
        val stats = (state as LockstepState.Degraded).stats
        assertEquals(36, stats.totalWidth)
        assertEquals(32, stats.offsets[8])
        assertEquals(5, stats.maxRings)
    }

    @Test
    fun `ready five rings wide two hundred`() {
        val state = host().resolve(model(5, 200))
        val stats = (state as LockstepState.Ready).stats
        assertEquals(1000, stats.totalWidth)
        assertEquals(400, stats.offsets[2])
        assertEquals(5, stats.maxRings)
    }
}
