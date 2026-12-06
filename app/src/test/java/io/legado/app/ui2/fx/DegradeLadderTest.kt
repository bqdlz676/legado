package io.legado.app.ui2.fx

import io.legado.app.ui2.fx.budget.DegradeLadder
import io.legado.app.ui2.fx.particle.ParticleStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DegradeLadderTest {

    @Test
    fun `full allowance maps to full level`() {
        assertEquals(DegradeLadder.LEVEL_FULL, DegradeLadder.levelFor(64, 64))
    }

    @Test
    fun `half allowance maps to half level`() {
        assertEquals(DegradeLadder.LEVEL_HALF, DegradeLadder.levelFor(32, 64))
    }

    @Test
    fun `quarter allowance maps to quarter level`() {
        assertEquals(DegradeLadder.LEVEL_QUARTER, DegradeLadder.levelFor(16, 64))
    }

    @Test
    fun `below quarter maps to residue level`() {
        assertEquals(DegradeLadder.LEVEL_RESIDUE, DegradeLadder.levelFor(8, 64))
    }

    @Test
    fun `level is monotonic non-increasing as allowance drops`() {
        val allowances = listOf(64, 48, 32, 24, 16, 8, 4, 0)
        val levels = allowances.map { DegradeLadder.levelFor(it, 64) }
        levels.zipWithNext().forEach { (a, b) -> assertTrue(a <= b) }
    }

    @Test
    fun `level clamps into valid range`() {
        assertEquals(DegradeLadder.LEVEL_FULL, DegradeLadder.clamp(-1))
        assertEquals(DegradeLadder.LEVEL_RESIDUE, DegradeLadder.clamp(9))
    }

    @Test
    fun `zero full budget falls back to residue`() {
        assertEquals(DegradeLadder.LEVEL_RESIDUE, DegradeLadder.levelFor(0, 0))
    }

    @Test
    fun `residue spots are always non-empty`() {
        assertTrue(DegradeLadder.residueSpots(64) >= 4)
        assertTrue(DegradeLadder.residueSpots(1) >= 4)
        assertTrue(DegradeLadder.residueSpots(0) >= 4)
    }

    @Test
    fun `glow retained only on first two levels`() {
        assertTrue(DegradeLadder.hasGlow(DegradeLadder.LEVEL_FULL))
        assertTrue(DegradeLadder.hasGlow(DegradeLadder.LEVEL_HALF))
        assertFalse(DegradeLadder.hasGlow(DegradeLadder.LEVEL_QUARTER))
        assertFalse(DegradeLadder.hasGlow(DegradeLadder.LEVEL_RESIDUE))
    }

    @Test
    fun `negative allowance clamps to residue`() {
        assertEquals(DegradeLadder.LEVEL_RESIDUE, DegradeLadder.levelFor(-5, 64))
    }

    @Test
    fun `particle stats merge is associative`() {
        val a = ParticleStats.Zero.bump(ParticleStats.Stat.EMITTED).bump(ParticleStats.Stat.EMITTED)
        val b = ParticleStats.Zero.bump(ParticleStats.Stat.RECYCLED)
        val c = ParticleStats.Zero.bump(ParticleStats.Stat.OVERFLOW).bump(ParticleStats.Stat.OVERFLOW)
        assertEquals(
            (a.merge(b)).merge(c).snapshot(),
            a.merge(b.merge(c)).snapshot(),
        )
    }

    @Test
    fun `zero stats is identity for merge`() {
        val a = ParticleStats.Zero.bump(ParticleStats.Stat.EMITTED).bump(ParticleStats.Stat.RECYCLED)
        assertEquals(a.snapshot(), ParticleStats.Zero.merge(a).snapshot())
        assertEquals(a.snapshot(), a.merge(ParticleStats.Zero).snapshot())
    }

    @Test
    fun `merge snapshot equals component-wise sum`() {
        val a = ParticleStats.Zero.bump(ParticleStats.Stat.EMITTED).bump(ParticleStats.Stat.EMITTED)
        val b = ParticleStats.Zero.bump(ParticleStats.Stat.RECYCLED).bump(ParticleStats.Stat.RECYCLED)
        val merged = a.merge(b).snapshot()
        assertEquals(a.snapshot().first + b.snapshot().first, merged.first)
        assertEquals(a.snapshot().second + b.snapshot().second, merged.second)
    }
}
