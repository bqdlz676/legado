package io.legado.app.core.host.lockloop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 回字环框单测：正例（内框不逾外框三分之一）/ 边界（恰抵三分之一、奇偶余数、内外相等）/
 * 非法（负值、内框越界、空态）三类齐，断言均为具体值。
 */
class LockloopHostTest {

    private fun host() = LockloopHost()

    private fun model(outer: Int, inner: Int) =
        LockloopModel(outer, inner, 1700000000000L)

    @Test
    fun `ready inner frame sits above third`() {
        val state = host().resolve(model(100, 40))
        assertTrue(state is LockloopState.Ready)
        val stats = (state as LockloopState.Ready).stats
        assertFalse(stats.tooSmall)
        assertEquals(30, stats.ringWidth)
        assertEquals(0, stats.residual)
        assertEquals(3, stats.layers)
    }

    @Test
    fun `ready inner equals third stays ready`() {
        val state = host().resolve(model(30, 10))
        val stats = (state as LockloopState.Ready).stats
        assertFalse(stats.tooSmall)
        assertEquals(10, stats.ringWidth)
        assertEquals(0, stats.residual)
        assertEquals(3, stats.layers)
    }

    @Test
    fun `ready odd gap leaves one residual`() {
        val state = host().resolve(model(101, 40))
        val stats = (state as LockloopState.Ready).stats
        assertFalse(stats.tooSmall)
        assertEquals(30, stats.ringWidth)
        assertEquals(1, stats.residual)
        assertEquals(3, stats.layers)
    }

    @Test
    fun `ready equal outer inner leaves zero ring width`() {
        val state = host().resolve(model(50, 50))
        val stats = (state as LockloopState.Ready).stats
        assertFalse(stats.tooSmall)
        assertEquals(0, stats.ringWidth)
        assertEquals(0, stats.residual)
        assertEquals(0, stats.layers)
    }

    @Test
    fun `ready large frame splits evenly`() {
        val state = host().resolve(model(300, 120))
        val stats = (state as LockloopState.Ready).stats
        assertFalse(stats.tooSmall)
        assertEquals(90, stats.ringWidth)
        assertEquals(0, stats.residual)
        assertEquals(3, stats.layers)
    }

    @Test
    fun `degraded inner below third narrows the heart`() {
        val state = host().resolve(model(90, 20))
        assertTrue(state is LockloopState.Degraded)
        val stats = (state as LockloopState.Degraded).stats
        assertTrue(stats.tooSmall)
        assertEquals(35, stats.ringWidth)
        assertEquals(0, stats.residual)
        assertEquals(2, stats.layers)
    }

    @Test
    fun `degraded inner one below third leaves residual one`() {
        val state = host().resolve(model(30, 9))
        val stats = (state as LockloopState.Degraded).stats
        assertTrue(stats.tooSmall)
        assertEquals(10, stats.ringWidth)
        assertEquals(1, stats.residual)
        assertEquals(3, stats.layers)
    }

    @Test
    fun `degraded tiny inner leaves wide ring`() {
        val state = host().resolve(model(60, 10))
        val stats = (state as LockloopState.Degraded).stats
        assertTrue(stats.tooSmall)
        assertEquals(25, stats.ringWidth)
        assertEquals(0, stats.residual)
        assertEquals(2, stats.layers)
    }

    @Test
    fun `empty when outer frame is zero`() {
        val state = host().resolve(model(0, 10))
        assertTrue(state is LockloopState.Empty)
    }

    @Test
    fun `empty when inner frame is zero`() {
        val state = host().resolve(model(50, 0))
        assertTrue(state is LockloopState.Empty)
    }

    @Test
    fun `failed when outer frame is negative`() {
        val state = host().resolve(model(-1, 20))
        assertTrue(state is LockloopState.Failed)
    }

    @Test
    fun `failed when inner frame is negative`() {
        val state = host().resolve(model(50, -2))
        assertTrue(state is LockloopState.Failed)
    }

    @Test
    fun `failed when inner exceeds outer`() {
        val state = host().resolve(model(40, 60))
        assertTrue(state is LockloopState.Failed)
    }

    @Test
    fun `failed negative outer beats zero inner`() {
        val state = host().resolve(model(-3, 0))
        assertTrue(state is LockloopState.Failed)
    }

    @Test
    fun `boundary one pixel frame holds zero layers`() {
        val state = host().resolve(model(1, 1))
        val stats = (state as LockloopState.Ready).stats
        assertFalse(stats.tooSmall)
        assertEquals(0, stats.ringWidth)
        assertEquals(0, stats.residual)
        assertEquals(0, stats.layers)
    }

    @Test
    fun `boundary ninety inner thirty stays ready`() {
        val state = host().resolve(model(90, 30))
        val stats = (state as LockloopState.Ready).stats
        assertFalse(stats.tooSmall)
        assertEquals(30, stats.ringWidth)
        assertEquals(0, stats.residual)
        assertEquals(3, stats.layers)
    }

    @Test
    fun `ready one twenty inner fifty`() {
        val state = host().resolve(model(120, 50))
        val stats = (state as LockloopState.Ready).stats
        assertFalse(stats.tooSmall)
        assertEquals(35, stats.ringWidth)
        assertEquals(0, stats.residual)
        assertEquals(3, stats.layers)
    }

    @Test
    fun `degraded eighty inner twenty`() {
        val state = host().resolve(model(80, 20))
        val stats = (state as LockloopState.Degraded).stats
        assertTrue(stats.tooSmall)
        assertEquals(30, stats.ringWidth)
        assertEquals(0, stats.residual)
        assertEquals(2, stats.layers)
    }

    @Test
    fun `ready forty five inner fifteen equals third`() {
        val state = host().resolve(model(45, 15))
        val stats = (state as LockloopState.Ready).stats
        assertFalse(stats.tooSmall)
        assertEquals(15, stats.ringWidth)
        assertEquals(0, stats.residual)
        assertEquals(3, stats.layers)
    }

    @Test
    fun `ready seventy seven inner twenty five`() {
        val state = host().resolve(model(77, 25))
        val stats = (state as LockloopState.Ready).stats
        assertFalse(stats.tooSmall)
        assertEquals(26, stats.ringWidth)
        assertEquals(0, stats.residual)
        assertEquals(2, stats.layers)
    }

    @Test
    fun `degraded sixty three inner nineteen`() {
        val state = host().resolve(model(63, 19))
        val stats = (state as LockloopState.Degraded).stats
        assertTrue(stats.tooSmall)
        assertEquals(22, stats.ringWidth)
        assertEquals(0, stats.residual)
        assertEquals(2, stats.layers)
    }

    @Test
    fun `ready twenty one inner seven`() {
        val state = host().resolve(model(21, 7))
        val stats = (state as LockloopState.Ready).stats
        assertFalse(stats.tooSmall)
        assertEquals(7, stats.ringWidth)
        assertEquals(0, stats.residual)
        assertEquals(3, stats.layers)
    }

    @Test
    fun `degraded fifty inner twelve`() {
        val state = host().resolve(model(50, 12))
        val stats = (state as LockloopState.Degraded).stats
        assertTrue(stats.tooSmall)
        assertEquals(19, stats.ringWidth)
        assertEquals(0, stats.residual)
        assertEquals(2, stats.layers)
    }

    @Test
    fun `ready ten inner four`() {
        val state = host().resolve(model(10, 4))
        val stats = (state as LockloopState.Ready).stats
        assertFalse(stats.tooSmall)
        assertEquals(3, stats.ringWidth)
        assertEquals(0, stats.residual)
        assertEquals(3, stats.layers)
    }

    @Test
    fun `degraded thirty three inner ten leaves residual one`() {
        val state = host().resolve(model(33, 10))
        val stats = (state as LockloopState.Degraded).stats
        assertTrue(stats.tooSmall)
        assertEquals(11, stats.ringWidth)
        assertEquals(1, stats.residual)
        assertEquals(3, stats.layers)
    }
}
