package io.legado.app.core.terrain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater

/**
 * Terrarium 瓦片解码单测（纯 JVM）。
 * 覆盖：路径解析、Terrarium 公式、合成 PNG 往返解码、非 PNG / 空字节拒绝、值域夹紧、
 * 真实 world z2–z5 抽样解码值域（验收硬线①：坏片计数 0）。
 *
 * 测试内自带最小 PNG 编码器（filter 0、CRC 写 0；解码器不校验 CRC），不引第三方图像库。
 */
class TerrariumTileTest {

    // ── 测试用最小 PNG 编码 ──────────────────────────────────────

    private fun be32(v: Int): ByteArray = byteArrayOf(
        (v ushr 24).toByte(), (v ushr 16).toByte(),
        (v ushr 8).toByte(), v.toByte(),
    )

    private fun chunk(type: String, data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(be32(data.size))
        out.write(type.toByteArray(Charsets.US_ASCII))
        out.write(data)
        out.write(ByteArray(4))
        return out.toByteArray()
    }

    /** 最小 RGB PNG 编码器：8-bit、非隔行、filter 0；像素回调给 RGB 三元组。 */
    private fun encodeRgbPng(
        width: Int,
        height: Int,
        pixel: (x: Int, y: Int) -> IntArray,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))

        val ihdr = ByteArray(13)
        System.arraycopy(be32(width), 0, ihdr, 0, 4)
        System.arraycopy(be32(height), 0, ihdr, 4, 4)
        ihdr[8] = 8
        ihdr[9] = 2 // colorType 2 = RGB
        out.write(chunk("IHDR", ihdr))

        val channels = 3
        val raw = ByteArray(height * (1 + width * channels))
        var p = 0
        for (y in 0 until height) {
            raw[p++] = 0 // filter 0 = None
            for (x in 0 until width) {
                val px = pixel(x, y)
                for (c in 0 until channels) raw[p++] = px[c].toByte()
            }
        }
        val deflater = Deflater()
        deflater.setInput(raw)
        deflater.finish()
        val comp = ByteArray(raw.size * 2 + 64)
        val n = deflater.deflate(comp)
        deflater.end()
        out.write(chunk("IDAT", comp.copyOf(n)))
        out.write(chunk("IEND", ByteArray(0)))
        return out.toByteArray()
    }

    @Test
    fun `resolvePath world and battle layouts`() {
        val world = TerrariumTiles.resolvePath(TerrariumTileRef(TerrariumLayer.WORLD, 5, 15, 0))
        assertEquals("map/heightmaps/world/z5/15_0.png", world)

        val battle = TerrariumTiles.resolvePath(
            TerrariumTileRef(TerrariumLayer.BATTLE, 10, 569, 390, campaign = "actium"),
        )
        assertEquals("map/heightmaps/battle/z10/actium/569_390.png", battle)
    }

    @Test
    fun `elevation applies terrarium formula`() {
        // R=128,G=0,B=0 → 128*256 - 32768 = 0 米。
        assertEquals(0f, TerrariumTiles.elevation(128, 0, 0), 1e-4f)
        // R=0,G=0,B=0 → 原始公式 -32768，按物理带下夹到 -12000。
        assertEquals(TerrariumTiles.ELEV_PHYSICAL_MIN, TerrariumTiles.elevation(0, 0, 0), 1e-4f)
    }

    @Test
    fun `decode synthetic rgb png roundtrips pixels`() {
        val png = encodeRgbPng(4, 4) { x, y -> intArrayOf(x * 64, y * 64, 128) }
        val tile = TerrariumTiles.decode(png)
        assertNotNull(tile)
        tile!!
        assertEquals(4, tile.width)
        assertEquals(4, tile.height)
        // 角点像素：(0,0) RGB(0,0,128)；(3,3) RGB(192,192,128)。
        val corner00 = TerrariumTiles.elevation(0, 0, 128)
        val corner33 = TerrariumTiles.elevation(192, 192, 128)
        assertEquals(corner00, tile.at(0, 0), 1e-4f)
        assertEquals(corner33, tile.at(3, 3), 1e-4f)
    }

    @Test
    fun `decode rejects empty and non png bytes`() {
        assertNull(TerrariumTiles.decode(null))
        assertNull(TerrariumTiles.decode(ByteArray(0)))
        val notPng = ByteArray(16) { 7 }
        assertNull(TerrariumTiles.decode(notPng))
    }

    @Test
    fun `decode clips outliers to physical band`() {
        // R=255,G=255,B=255 → 255*256+255+255/256-32768 ≈ 32767 米，上夹到 9000。
        val high = TerrariumTiles.elevation(255, 255, 255)
        assertEquals(TerrariumTiles.ELEV_PHYSICAL_MAX, high, 1e-4f)
        // R=0,G=0,B=0 → -32768，下夹到 -12000。
        val low = TerrariumTiles.elevation(0, 0, 0)
        assertEquals(TerrariumTiles.ELEV_PHYSICAL_MIN, low, 1e-4f)
    }

    @Test
    fun `real world tiles decode within physical band with zero bad tiles`() {
        // 验收硬线①：world z2–z5 抽样逐片解码，高程必须落在物理带 [-12000, 9000]，坏片 0。
        // z2/z3 全量；z4/z5 按步长抽样（全量约 1300 片，避免单测解压过载）。
        val strides = mapOf(2 to 1, 3 to 1, 4 to 2, 5 to 4)
        var sampled = 0
        var badTiles = 0
        for (z in 2..5) {
            val dir = TerrainTestAssets.worldLevelDir(z) ?: continue
            val files = dir.listFiles { it.name.endsWith(".png") } ?: continue
            val stride = strides[z] ?: 1
            files.forEachIndexed { index, file ->
                if (index % stride != 0) return@forEachIndexed
                val bytes = runCatching { file.readBytes() }.getOrNull() ?: return@forEachIndexed
                val tile = TerrariumTiles.decode(bytes, z, 0, 0)
                sampled++
                if (tile == null) {
                    badTiles++
                    return@forEachIndexed
                }
                for (i in 0 until tile.size) {
                    val e = tile.valueAt(i)
                    if (!e.isFinite() || e < TerrariumTiles.ELEV_PHYSICAL_MIN ||
                        e > TerrariumTiles.ELEV_PHYSICAL_MAX
                    ) {
                        badTiles++
                        break
                    }
                }
            }
        }
        assertTrue("抽样瓦片数应 > 0（资产缺失则本跑跳过）", sampled > 0)
        assertEquals(0, badTiles)
    }

    @Test
    fun `real asset spot tile loads finite elevations`() {
        val bytes = TerrainTestAssets.readBytes("map/heightmaps/world/z5/15_0.png") ?: return
        val tile = TerrariumTiles.decode(bytes, 5, 15, 0) ?: return
        for (i in 0 until tile.size step 64) {
            assertTrue(tile.valueAt(i).isFinite())
        }
    }
}
