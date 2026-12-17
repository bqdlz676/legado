package io.legado.app.ui.map.globe.offline

import io.legado.app.ui.map.globe.GlobeConfig
import io.legado.app.ui.map.globe.terrain.LandCoverPngDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * 切片-19 / 审计 19-7、19-8：捆绑 2K 纹理资产台账、本地缓存命中判定与首开预算单测。
 *
 * 覆盖：
 *  ① 三张捆绑 PNG 随包就位，IHDR 宽高 2048×1024，纯 JVM 解码器可出整幅栅格；
 *  ② 捆绑种类 + 台账真实缓存 = 本地命中；未捆绑种类不记本地缓存；
 *  ③ 首开 ≤800ms 预算含端点（800 过、801 超）。
 */
class GlobeTextureBundlesTest {

    private fun repositoryRoot(): File {
        val userDirectory = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        return generateSequence(userDirectory) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    /** 读 PNG IHDR 宽高（纯 JVM 字节解析，不依赖解码库）。 */
    private fun ihdrSize(png: File): Pair<Int, Int> {
        val b = Files.readAllBytes(png.toPath())
        val sig = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        for (i in 0..7) assertEquals("PNG 签名错：${png.name}", sig[i], b[i])
        val width = be32(b, 16)
        val height = be32(b, 20)
        return width to height
    }

    private fun be32(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or
            ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or
            (b[off + 3].toInt() and 0xFF)

    @Test
    fun `三张捆绑纹理存在且 IHDR 为 2048 1024`() {
        val root = repositoryRoot()
        val expected = listOf(
            TextureKind.DAY_SATELLITE,
            TextureKind.NIGHT_CITY,
            TextureKind.CLOUDS,
        )
        expected.forEach { kind ->
            val path = GlobeTextureAssets.assetPath(kind)!!
            val png = File(root, "app/src/main/assets/$path")
            assertTrue("捆绑纹理缺失：${png.path}", png.isFile)
            assertEquals(2048 to 1024, ihdrSize(png))
            val decoded = LandCoverPngDecoder.decode(png.readBytes())
            assertNotNull("解码器读不出：$path", decoded)
            assertEquals(2048 * 1024, decoded!!.size)
        }
    }

    @Test
    fun `捆绑种类登记本地资产未捆绑种类不留路径`() {
        assertTrue(GlobeTextureAssets.hasBundledAsset(TextureKind.DAY_SATELLITE))
        assertTrue(GlobeTextureAssets.hasBundledAsset(TextureKind.NIGHT_CITY))
        assertTrue(GlobeTextureAssets.hasBundledAsset(TextureKind.CLOUDS))
        assertFalse(GlobeTextureAssets.hasBundledAsset(TextureKind.ELEVATION))
        assertFalse(GlobeTextureAssets.hasBundledAsset(TextureKind.LANDCOVER))

        assertEquals("map/globe/day_blue_marble_2k.png", GlobeTextureAssets.assetPath(TextureKind.DAY_SATELLITE))
        assertEquals("map/globe/night_black_marble_2k.png", GlobeTextureAssets.assetPath(TextureKind.NIGHT_CITY))
        assertEquals("map/globe/clouds_2k.png", GlobeTextureAssets.assetPath(TextureKind.CLOUDS))
    }

    @Test
    fun `本地缓存命中需捆绑资产与台账同时就位`() {
        val cache = TextureCache()
        // 台账未记真实缓存：捆绑种类也不算本地命中，落既有兜底链。
        assertFalse(GlobeTextureCachePlan.isLocalCached(TextureKind.DAY_SATELLITE, cache))
        assertFalse(GlobeTextureCachePlan.isLocalCached(TextureKind.DAY_SATELLITE, false))

        cache.record(TextureKind.DAY_SATELLITE, AssetStatus.READY_CACHED, IntArray(4))
        cache.record(TextureKind.NIGHT_CITY, AssetStatus.READY_CACHED, IntArray(4))
        cache.record(TextureKind.CLOUDS, AssetStatus.READY_CACHED, IntArray(4))

        assertTrue(GlobeTextureCachePlan.isLocalCached(TextureKind.DAY_SATELLITE, true))
        assertTrue(GlobeTextureCachePlan.isLocalCached(TextureKind.NIGHT_CITY, cache))
        assertTrue(GlobeTextureCachePlan.isLocalCached(TextureKind.CLOUDS, cache))
        // 未捆绑种类台账即便记缓存，也不走本地资产目录。
        assertFalse(GlobeTextureCachePlan.isLocalCached(TextureKind.ELEVATION, true))
    }

    @Test
    fun `首开预算 800ms 含端点 801 超`() {
        assertEquals(800, GlobeConfig.FIRST_LOAD_MS)
        assertTrue(GlobeTextureCachePlan.firstLoadWithinBudget(0))
        assertTrue(GlobeTextureCachePlan.firstLoadWithinBudget(800))
        assertFalse(GlobeTextureCachePlan.firstLoadWithinBudget(801))
        assertFalse(GlobeTextureCachePlan.firstLoadWithinBudget(1_500))
    }
}
