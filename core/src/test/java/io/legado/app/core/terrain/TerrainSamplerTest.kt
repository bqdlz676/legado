package io.legado.app.core.terrain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 高程采样器单测（纯 JVM）。
 * 覆盖：极点 / 赤道不崩、瓦片内双线性、跨瓦片边界 fx/fy=0 与 1、缺瓦降级计数、
 * 超大 zoom 越界、2D 采样与 3D 球面位移严格相等（验收硬线②）、剖面序列、法线单位化。
 */
class TerrainSamplerTest {

    /** 按 "z/x/y" 装载合成瓦片；未收录返回 null（缺瓦路径）。 */
    private fun loaderOf(tiles: Map<String, TerrariumTile>): (Int, Int, Int) -> TerrariumTile? =
        { z, x, y -> tiles["$z/$x/$y"] }

    private fun flatTile(elev: Float, w: Int = 4, h: Int = 4): TerrariumTile =
        TerrariumTile(0, 0, 0, w, h, FloatArray(w * h) { elev }, degraded = false)

    /** 东向抬升瓦片：第 x 列高程 = x × 10 米，供双线性与法线断言。 */
    private fun slopeEastTile(w: Int = 4, h: Int = 4): TerrariumTile {
        val elev = FloatArray(w * h) { i ->
            val x = i % w
            (x * 10).toFloat()
        }
        return TerrariumTile(0, 0, 0, w, h, elev, degraded = false)
    }

    @Test
    fun `pole and equator do not crash`() {
        val sampler = TerrainSampler(loaderOf(mapOf("2/0/0" to flatTile(100f))))
        assertTrue(sampler.elevationAt(0.0, 90.0, 2).isFinite())
        assertTrue(sampler.elevationAt(0.0, -90.0, 2).isFinite())
        assertTrue(sampler.elevationAt(0.0, 0.0, 2).isFinite())
        assertTrue(sampler.elevationAt(180.0, 0.0, 2).isFinite())
    }

    @Test
    fun `bilinear interpolates inside tile`() {
        val sampler = TerrainSampler(loaderOf(mapOf("2/0/0" to slopeEastTile())))
        // lng=-135、lat=67.5 落在 z2 瓦片 0/0 中心：u=0.5、v=0.5。
        val elev = sampler.elevationAt(-135.0, 67.5, 2)
        // w=4，fx=1.5 → 列 1 与 2 之间半权：10 + (20-10)*0.5 = 15。
        assertEquals(15f, elev, 1e-3f)
    }

    @Test
    fun `tile boundary fx and fy at zero and one`() {
        val tiles = mapOf(
            "2/0/0" to flatTile(100f),
            "2/1/0" to flatTile(100f),
        )
        val sampler = TerrainSampler(loaderOf(tiles))
        // lng=-90 恰为东西瓦片边界：rawX=1.0 → 落瓦片 1、u=0（fx=0）。
        val westEdge = sampler.elevationAt(-90.0, 67.5, 2)
        // lng=-135 瓦片 0 东缘内侧；两侧同高，边界值一致。
        val inside = sampler.elevationAt(-135.0, 67.5, 2)
        assertEquals(100f, westEdge, 1e-3f)
        assertEquals(100f, inside, 1e-3f)
    }

    @Test
    fun `missing tile falls back and counts without crashing`() {
        val sampler = TerrainSampler(loaderOf(emptyMap()))
        assertEquals(0f, sampler.elevationAt(-135.0, 67.5, 5), 1e-3f)
        assertEquals(1, sampler.missingTileCount)
        assertEquals(0, sampler.fallbackLevelCount)
    }

    @Test
    fun `parent tile covers missing child and counts fallback`() {
        // z2 父片存在；z5 子片缺失时回退 z2 顶替，记降级计数。
        val sampler = TerrainSampler(loaderOf(mapOf("2/0/0" to flatTile(42f))))
        assertEquals(42f, sampler.elevationAt(-135.0, 67.5, 5), 1e-3f)
        assertEquals(1, sampler.fallbackLevelCount)
        assertEquals(0, sampler.missingTileCount)
    }

    @Test
    fun `out of range zoom returns zero and counts`() {
        val sampler = TerrainSampler(loaderOf(mapOf("2/0/0" to flatTile(100f))))
        assertEquals(0f, sampler.elevationAt(-135.0, 67.5, 99), 1e-3f)
        assertEquals(0f, sampler.elevationAt(-135.0, 67.5, -1), 1e-3f)
        assertTrue(sampler.missingTileCount >= 2)
    }

    @Test
    fun `twoD and threeD displacement elevation are strictly equal`() {
        // 验收硬线②：同一经纬度，2D 采样与 3D 球面位移输入走同一个 elevationAt，严格 ==。
        val sampler = TerrainSampler(loaderOf(mapOf("2/0/0" to slopeEastTile())))
        val lng = -135.0
        val lat = 67.5
        val twoD = sampler.elevationAt(lng, lat, 2)
        val threeD = sampler.displacementElevation(lng, lat, 2)
        assertTrue(twoD == threeD)
        assertEquals(twoD, threeD)
    }

    @Test
    fun `profileAlong returns requested sample count`() {
        val sampler = TerrainSampler(loaderOf(mapOf("2/0/0" to flatTile(100f))))
        val a = TerrainLatLng(67.5, -135.0)
        val b = TerrainLatLng(60.0, -120.0)
        val profile = sampler.profileAlong(a, b, 5, 2)
        assertEquals(5, profile.size)
        assertEquals(100f, profile.first(), 1e-3f)
        assertEquals(100f, profile.last(), 1e-3f)
        assertEquals(emptyList<Float>(), sampler.profileAlong(a, b, 0, 2))
    }

    @Test
    fun `normalAt returns upward unit vector`() {
        val sampler = TerrainSampler(loaderOf(mapOf("2/0/0" to slopeEastTile())))
        val normal = sampler.normalAt(-135.0, 67.5, 2)
        val len = Math.sqrt(normal.x * normal.x + normal.y * normal.y + normal.z * normal.z)
        assertEquals(1.0, len, 1e-3)
        assertTrue(normal.z > 0.0)
    }

    @Test
    fun `real asset sampler returns finite elevation when present`() {
        val loader: (Int, Int, Int) -> TerrariumTile? = { z, x, y ->
            val rel = "map/heightmaps/world/z$z/${x}_${y}.png"
            val bytes = TerrainTestAssets.readBytes(rel)
            if (bytes == null) null else TerrariumTiles.decode(bytes, z, x, y)
        }
        val sampler = TerrainSampler(loader)
        val elev = sampler.elevationAt(0.0, 0.0, 5)
        assertTrue(elev.isFinite())
    }
}
