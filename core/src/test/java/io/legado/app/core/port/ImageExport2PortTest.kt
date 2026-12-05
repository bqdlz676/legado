package io.legado.app.core.port

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ImageExport2Port] 契约单测（纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住导出端口的产物口径与参数契约；不锁生产实现。
 * 断言分组：正常 5 条 / 边界 5 条 / 单位与参数顺序 5 条。
 */
class ImageExport2PortTest {

    /** PNG 文件头魔数：89 50 4E 47 0D 0A 1A 0A。 */
    private val pngMagic = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
    )

    /** 内存桩： canned 产物可注入；失败开关把两个方法都收敛为 `null`。 */
    private class FakeImageExport2Port : ImageExport2Port {
        var pngBytes: ByteArray? = null
        var svgText: String? = null
        var fail = false
        var lastImage: RasterImage? = null
        var lastVec: VectorArt? = null

        override fun exportPng(image: RasterImage): ByteArray? {
            lastImage = image
            if (fail) return null
            return pngBytes?.copyOf()
        }

        override fun exportSvg(vec: VectorArt): String? {
            lastVec = vec
            if (fail) return null
            return svgText
        }
    }

    private fun raster(width: Int, height: Int, pixels: IntArray) =
        RasterImage(width = width, height = height, argb = pixels)

    // ---- 正常口径 ----

    @Test
    fun `exportPng returns canned bytes verbatim`() {
        val port = FakeImageExport2Port()
        port.pngBytes = pngMagic + byteArrayOf(1, 2, 3)
        val out = port.exportPng(raster(2, 2, IntArray(4) { 0xFF }))
        assertArrayEquals(pngMagic + byteArrayOf(1, 2, 3), out)
    }

    @Test
    fun `exported png bytes begin with PNG magic`() {
        val port = FakeImageExport2Port()
        port.pngBytes = pngMagic + byteArrayOf(9)
        val out = port.exportPng(raster(1, 1, IntArray(1) { 0 }))
        requireNotNull(out)
        assertArrayEquals(pngMagic, out.copyOfRange(0, 8))
    }

    @Test
    fun `exportSvg returns canned svg text`() {
        val port = FakeImageExport2Port()
        port.svgText = "<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>"
        assertEquals("<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>", port.exportSvg(sampleVec()))
    }

    @Test
    fun `exportSvg result is a string not a byte array`() {
        val port = FakeImageExport2Port()
        port.svgText = "<svg/>"
        val out = port.exportSvg(sampleVec())
        assertTrue(out is String)
        assertEquals("<svg/>", out)
    }

    @Test
    fun `raster dimensions are recorded on the fake`() {
        val port = FakeImageExport2Port()
        port.pngBytes = pngMagic
        port.exportPng(raster(3, 4, IntArray(12) { 0 }))
        requireNotNull(port.lastImage)
        assertEquals(3, port.lastImage!!.width)
        assertEquals(4, port.lastImage!!.height)
    }

    // ---- 边界口径 ----

    @Test
    fun `exportPng failure returns null`() {
        val port = FakeImageExport2Port()
        port.fail = true
        assertNull(port.exportPng(raster(1, 1, IntArray(1) { 0 })))
    }

    @Test
    fun `exportSvg failure returns null`() {
        val port = FakeImageExport2Port()
        port.fail = true
        assertNull(port.exportSvg(sampleVec()))
    }

    @Test
    fun `empty path list vector still yields svg text`() {
        val port = FakeImageExport2Port()
        port.svgText = "<svg></svg>"
        val vec = VectorArt(width = 10, height = 10, paths = emptyList())
        assertEquals("<svg></svg>", port.exportSvg(vec))
    }

    @Test
    fun `failure path does not throw`() {
        val port = FakeImageExport2Port()
        port.fail = true
        var threw = false
        try {
            port.exportPng(raster(1, 1, IntArray(1) { 0 }))
            port.exportSvg(sampleVec())
        } catch (e: Throwable) {
            threw = true
        }
        assertFalse(threw)
    }

    @Test
    fun `repeated calls return same canned result`() {
        val port = FakeImageExport2Port()
        port.pngBytes = pngMagic
        assertEquals(port.exportPng(raster(1, 1, IntArray(1) { 0 }))?.toList(),
            port.exportPng(raster(1, 1, IntArray(1) { 0 }))?.toList())
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `exportPng takes a single raster argument`() {
        val port = FakeImageExport2Port()
        port.pngBytes = pngMagic
        port.exportPng(raster(2, 3, IntArray(6) { 0 }))
        // 契约：唯一入参即位图描述，不带画布句柄 / 质量等级等平台形参。
        requireNotNull(port.lastImage)
        assertEquals(2, port.lastImage!!.width)
    }

    @Test
    fun `exportSvg takes a single vector argument`() {
        val port = FakeImageExport2Port()
        port.svgText = "<svg/>"
        port.exportSvg(sampleVec())
        requireNotNull(port.lastVec)
        assertEquals(10, port.lastVec!!.width)
    }

    @Test
    fun `argb length equals width times height`() {
        val image = raster(2, 3, IntArray(6) { 0xFF })
        assertEquals(image.width * image.height, image.argb.size)
    }

    @Test
    fun `png magic first byte is 0x89 and fourth byte is G`() {
        val port = FakeImageExport2Port()
        port.pngBytes = pngMagic
        val out = port.exportPng(raster(1, 1, IntArray(1) { 0 }))
        requireNotNull(out)
        assertEquals(0x89.toByte(), out[0])
        assertEquals(0x47, out[3].toInt() and 0xFF) // 'G' in "PNG"
    }

    @Test
    fun `vector path carries d string and nullable colors`() {
        val path = VectorPath(d = "M0 0 L1 1", fillArgb = null, strokeArgb = 0xFF000000.toInt(), strokeWidth = 1.5)
        assertEquals("M0 0 L1 1", path.d)
        assertNull(path.fillArgb)
        assertEquals(0xFF000000.toInt(), path.strokeArgb)
        assertEquals(1.5, path.strokeWidth)
    }

    private fun sampleVec() = VectorArt(
        width = 10,
        height = 10,
        paths = listOf(VectorPath(d = "M0 0", fillArgb = null, strokeArgb = null, strokeWidth = null)),
    )
}
