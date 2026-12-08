package io.legado.app.core.map3d.terrain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * map3d/terrain 纯计算单测（纯 JVM，JUnit4）。
 * 覆盖：双线性端点 / 中心插值、越界钳边、控制点不足回落常量、非有限回落、
 * 山脊衰减档位、LOD 阈值含等号边界、预算降档留痕与钳底。
 */
class TerrainComputeTest {

    private fun field(fallback: Double = 7.0): ElevationField =
        ElevationField.create(
            heights = listOf(listOf(0.0, 10.0), listOf(10.0, 20.0)),
            west = 0.0,
            east = 100.0,
            north = 50.0,
            south = 0.0,
            fallbackConstant = fallback,
        )

    @Test
    fun `bilinear endpoints match knots`() {
        val f = field()
        assertEquals(0.0, f.sample(0.0, 0.0), 1e-9)
        assertEquals(10.0, f.sample(1.0, 0.0), 1e-9)
        assertEquals(10.0, f.sample(0.0, 1.0), 1e-9)
        assertEquals(20.0, f.sample(1.0, 1.0), 1e-9)
    }

    @Test
    fun `bilinear center interpolates`() {
        assertEquals(10.0, field().sample(0.5, 0.5), 1e-9)
    }

    @Test
    fun `out of bounds clamps to edge`() {
        val f = field()
        assertEquals(f.sample(0.0, 0.5), f.sample(-0.2, 0.5), 1e-9)
        assertEquals(f.sample(1.0, 0.5), f.sample(1.5, 0.5), 1e-9)
        assertEquals(f.sample(0.5, 0.0), f.sample(0.5, -0.4), 1e-9)
    }

    @Test
    fun `insufficient knots fall back to constant`() {
        val empty = ElevationField.create(emptyList(), 0.0, 100.0, 50.0, 0.0, 7.0)
        assertEquals(7.0, empty.sample(0.5, 0.5), 1e-9)
        val oneRow = ElevationField.create(listOf(listOf(1.0, 2.0)), 0.0, 100.0, 50.0, 0.0, 7.0)
        assertEquals(7.0, oneRow.sample(0.5, 0.5), 1e-9)
        val oneCol = ElevationField.create(listOf(listOf(1.0), listOf(2.0)), 0.0, 100.0, 50.0, 0.0, 7.0)
        assertEquals(7.0, oneCol.sample(0.5, 0.5), 1e-9)
    }

    @Test
    fun `non finite coord falls back`() {
        assertEquals(7.0, field().sample(Double.NaN, 0.5), 1e-9)
        assertEquals(7.0, field().sampleLatLng(Double.POSITIVE_INFINITY, 50.0), 1e-9)
    }

    @Test
    fun `lat lng maps to center height`() {
        assertEquals(10.0, field().sampleLatLng(25.0, 50.0), 1e-9)
    }

    @Test
    fun `ridge profile peak and decay`() {
        assertEquals(1.0, RidgeProfile.SHARP.heightAt(0.0), 1e-9)
        assertEquals(0.5, RidgeProfile.SLOPE.heightAt(0.5), 1e-9)
        assertEquals(0.0, RidgeProfile.RIDGE.heightAt(1.0), 1e-9)
        assertTrue(RidgeProfile.SHARP.heightAt(1.0) > 0.0)
        assertTrue(RidgeProfile.SHARP.heightAt(1.0) < 0.1)
    }

    @Test
    fun `lod thresholds inclusive boundaries`() {
        val lod = TerrainLod.DEFAULT
        assertEquals(LodTier.NEAR, lod.pick(300.0, 500.0))
        // 屏幕高 500 ≥ 240 近档阈值，近条件优先于距离远档判定，落 NEAR。
        assertEquals(LodTier.NEAR, lod.pick(1200.0, 500.0))
        assertEquals(LodTier.MID, lod.pick(600.0, 100.0))
        assertEquals(LodTier.NEAR, lod.pick(600.0, 240.0))
        assertEquals(LodTier.FAR, lod.pick(600.0, 80.0))
        assertEquals(LodTier.FAR, lod.pick(Double.NaN, 100.0))
    }

    @Test
    fun `budget keeps tier within cap`() {
        val b = TerrainBudget.DEFAULT
        val ok = b.allocate(LodTier.NEAR, 1000)
        assertEquals(LodTier.NEAR, ok.tier)
        assertFalse(ok.downgraded)
        assertEquals(1000, ok.allocatedCells)
    }

    @Test
    fun `negative requested cells clamp to zero without downgrade`() {
        val b = TerrainBudget.DEFAULT
        val a = b.allocate(LodTier.NEAR, -5)
        assertFalse(a.downgraded)
        assertFalse(a.clamped)
        assertEquals(0, a.allocatedCells)
    }

    @Test
    fun `budget downgrades over cap with trace`() {
        val b = TerrainBudget.DEFAULT
        val d1 = b.allocate(LodTier.NEAR, 5000)
        assertEquals(LodTier.MID, d1.tier)
        assertTrue(d1.downgraded)
        assertEquals(LodTier.NEAR, d1.fromTier)
        assertEquals(2048, d1.allocatedCells)
        val d2 = b.allocate(LodTier.MID, 3000)
        assertEquals(LodTier.FAR, d2.tier)
        assertEquals(1024, d2.allocatedCells)
        val d3 = b.allocate(LodTier.FAR, 5000)
        assertTrue(d3.clamped)
        assertEquals(1024, d3.allocatedCells)
    }
}
