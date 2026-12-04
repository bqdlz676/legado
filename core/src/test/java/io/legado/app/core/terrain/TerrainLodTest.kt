package io.legado.app.core.terrain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地形 LOD 单测（纯 JVM）。
 * 覆盖：距离档位边界、pickZoom 永不返回 null（验收硬线③）、相邻层级夹取、混合权重区间、
 * LOD 采样器委托 TerrainSampler、断级插值补齐。
 */
class TerrainLodTest {

    @Test
    fun `pickZoom bands by distance`() {
        assertEquals(TerrainLod.MIN_ZOOM, TerrainLod.pickZoom(300.0))
        assertEquals(4, TerrainLod.pickZoom(100.0))
        assertEquals(6, TerrainLod.pickZoom(30.0))
        assertEquals(8, TerrainLod.pickZoom(5.0))
    }

    @Test
    fun `pickZoom boundary distances stay in range and never null`() {
        // 验收硬线③：边界距离与非法输入（NaN / 负 / 0）都返回合法层级，不返回 null。
        val cases = listOf(200.0, 50.0, 10.0, 0.0, -5.0, Double.NaN, Double.POSITIVE_INFINITY)
        for (d in cases) {
            val z = TerrainLod.pickZoom(d)
            assertTrue(z in TerrainLod.MIN_ZOOM..TerrainLod.MAX_ZOOM)
        }
        // 边界点归属：>200 → z2；≥50 → z4；≥10 → z6；其余 → z8。
        assertEquals(TerrainLod.MIN_ZOOM, TerrainLod.pickZoom(200.0))
        assertEquals(4, TerrainLod.pickZoom(50.0))
        assertEquals(6, TerrainLod.pickZoom(10.0))
        assertEquals(8, TerrainLod.pickZoom(9.9))
    }

    @Test
    fun `neighbors clamp to zoom range`() {
        val low = TerrainLod.neighbors(TerrainLod.MIN_ZOOM)
        assertEquals(TerrainLod.MIN_ZOOM, low.first)
        assertEquals(3, low.second)

        val high = TerrainLod.neighbors(TerrainLod.MAX_ZOOM)
        assertEquals(9, high.first)
        assertEquals(TerrainLod.MAX_ZOOM, high.second)
    }

    @Test
    fun `blendWeight stays within zero one`() {
        assertEquals(0f, TerrainLod.blendWeight(300.0), 1e-6f)
        assertEquals(1f, TerrainLod.blendWeight(5.0), 1e-6f)
        val mid = TerrainLod.blendWeight(30.0)
        assertTrue(mid in 0f..1f)
    }

    @Test
    fun `lod sampler delegates elevation to terrain sampler`() {
        val requestedZooms = ArrayList<Int>()
        val sampler = TerrainSampler { z, _, _ ->
            requestedZooms += z
            TerrariumTile(0, 0, 0, 4, 4, FloatArray(16) { 42f }, degraded = false)
        }
        val lod = TerrainLodSampler(sampler)
        // 30km 落 z6 档。
        val elev = lod.elevationAt(-135.0, 67.5, 30.0)
        assertEquals(42f, elev, 1e-3f)
        assertTrue(requestedZooms.contains(6))
    }

    @Test
    fun `interpolated elevation blends adjacent levels`() {
        // 高程随层级线性抬升：z5=150、z7=210；30km 权重 ≈ 0.895，插值落在两级之间。
        val sampler = TerrainSampler { z, _, _ ->
            val elev = (z * 30).toFloat()
            TerrariumTile(0, 0, 0, 4, 4, FloatArray(16) { elev }, degraded = false)
        }
        val lod = TerrainLodSampler(sampler)
        val mixed = lod.interpolatedElevation(-135.0, 67.5, 30.0)
        assertTrue(mixed > 150f && mixed < 210f)
    }
}
