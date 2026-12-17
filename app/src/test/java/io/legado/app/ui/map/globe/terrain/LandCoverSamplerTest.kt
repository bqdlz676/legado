package io.legado.app.ui.map.globe.terrain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 切片-17 覆盖图采样器单测：颜色 → 覆盖类型、经纬 ↔ 像元映射边界、缺件回退 fbm、真实 PNG 解码归类。
 * 纯 JVM，不引用 Android 类型。
 */
class LandCoverSamplerTest {

    private val source = TerrainSource()

    private fun filledPixels(color: Int) =
        IntArray(LandCoverSampler.SIZE * LandCoverSampler.SIZE) { color }

    @Test
    fun `exact palette color maps to matching cover type`() {
        CoverType.entries.forEach { type ->
            assertEquals(type, LandCoverSampler(filledPixels(type.hex), source).coverType(30.0, 120.0))
        }
    }

    @Test
    fun `nearby shade still classifies to same biome`() {
        val shade = (0x2D + 8 shl 16) or (0x5A + 8 shl 8) or (0x27 + 8)
        assertEquals(CoverType.FOREST, LandCoverSampler(filledPixels(shade), source).coverType(30.0, 120.0))
    }

    @Test
    fun `uv to pixel clamps at lng 180 and lat 90`() {
        val (uNorth, vNorth) = LandCoverSampler.uvOf(90.0, 180.0)
        assertEquals(0, LandCoverSampler.pixelYOfV(vNorth))
        assertEquals(LandCoverSampler.SIZE - 1, LandCoverSampler.pixelXOfU(uNorth))
        val (uSouth, vSouth) = LandCoverSampler.uvOf(-90.0, -180.0)
        assertEquals(LandCoverSampler.SIZE - 1, LandCoverSampler.pixelYOfV(vSouth))
        assertEquals(0, LandCoverSampler.pixelXOfU(uSouth))
    }

    @Test
    fun `out of range uv clamps to edge pixels`() {
        assertEquals(0, LandCoverSampler.pixelXOfU(-0.2))
        assertEquals(LandCoverSampler.SIZE - 1, LandCoverSampler.pixelXOfU(1.5))
        assertEquals(0, LandCoverSampler.pixelYOfV(-0.2))
        assertEquals(LandCoverSampler.SIZE - 1, LandCoverSampler.pixelYOfV(1.5))
    }

    @Test
    fun `pixel to lat lng roundtrips near equator prime meridian`() {
        val (lat, lng) = LandCoverSampler.latLngOfPixel(256, 256)
        assertEquals(0.0, lat, 180.0 / LandCoverSampler.SIZE)
        assertEquals(0.0, lng, 360.0 / LandCoverSampler.SIZE)
    }

    @Test
    fun `null pixels fall back to source fbm cover type`() {
        val sampler = LandCoverSampler(null, source)
        assertEquals(source.coverType(30.0, 120.0), sampler.coverType(30.0, 120.0))
        assertEquals(source.coverType(-15.0, -60.0), sampler.coverType(-15.0, -60.0))
    }

    @Test
    fun `null pixels sample mirrors source sample cover`() {
        val sampler = LandCoverSampler(null, source)
        assertEquals(source.sample(30.0, 120.0).cover, sampler.sample(30.0, 120.0).cover)
    }

    @Test
    fun `wrong sized pixels are rejected by constructor`() {
        var threw = false
        try { LandCoverSampler(IntArray(16), source) } catch (_: IllegalArgumentException) { threw = true }
        assertTrue(threw)
    }

    @Test
    fun `decoded landcover asset classifies through sampler`() {
        val root = repositoryRoot()
        val png = File(root, "app/src/main/assets/map/terrain/landcover_512.png")
        assertTrue("覆盖图资产缺失：${png.path}", png.isFile)
        val decoded = LandCoverPngDecoder.decode(png.readBytes())
        assertNotNull(decoded)
        assertEquals(LandCoverSampler.SIZE * LandCoverSampler.SIZE, decoded!!.size)

        val sampler = LandCoverSampler(decoded)
        val byType = CoverType.entries.associateWith { mutableListOf<Pair<Int, Int>>() }
        for (y in 0 until LandCoverSampler.SIZE step 4) {
            for (x in 0 until LandCoverSampler.SIZE step 4) {
                val c = decoded[y * LandCoverSampler.SIZE + x]
                val t = CoverType.nearest((c ushr 16) and 0xFF, (c ushr 8) and 0xFF, c and 0xFF)
                byType[t]!!.add(x to y)
            }
        }
        assertTrue(byType[CoverType.WATER]!!.isNotEmpty())
        assertTrue(byType[CoverType.ICE]!!.isNotEmpty())
        assertTrue(byType[CoverType.FOREST]!!.isNotEmpty())
        val forest = byType[CoverType.FOREST]!!.first()
        val (lat, lng) = LandCoverSampler.latLngOfPixel(forest.first, forest.second)
        assertEquals(CoverType.FOREST, sampler.coverType(lat, lng))
    }

    private fun repositoryRoot(): File {
        val cwd = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        return generateSequence(cwd) { it.parentFile }.first { File(it, "app/src/main").isDirectory }
    }
}
