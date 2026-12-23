package io.legado.app.model.contentgate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 图片字节探针单测（R56）。
 *
 * 覆盖五类魔数识别、空字节、声明长度比对、未知格式收口；全部手写字节比较，不依赖解码器。
 */
class ImageByteProbeTest {

    private fun hex(vararg bytes: Int) = ByteArray(bytes.size) { bytes[it].toByte() }

    @Test
    fun `detects five magic formats`() {
        assertEquals(ImageByteProbe.Format.JPEG, ImageByteProbe.detectFormat(hex(0xFF, 0xD8, 0xFF, 0xE0)))
        assertEquals(
            ImageByteProbe.Format.PNG,
            ImageByteProbe.detectFormat(hex(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)),
        )
        assertEquals(ImageByteProbe.Format.GIF, ImageByteProbe.detectFormat(hex(0x47, 0x49, 0x46, 0x38, 0x37, 0x61)))
        assertEquals(ImageByteProbe.Format.GIF, ImageByteProbe.detectFormat(hex(0x47, 0x49, 0x46, 0x38, 0x39, 0x61)))
        assertEquals(
            ImageByteProbe.Format.WEBP,
            ImageByteProbe.detectFormat(hex(0x52, 0x49, 0x46, 0x46, 0x00, 0x00, 0x00, 0x00, 0x57, 0x45, 0x42, 0x50)),
        )
        assertEquals(
            ImageByteProbe.Format.AVIF,
            ImageByteProbe.detectFormat(hex(0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70, 0x61, 0x76, 0x69, 0x66)),
        )
        assertEquals(
            ImageByteProbe.Format.AVIF,
            ImageByteProbe.detectFormat(hex(0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70, 0x61, 0x76, 0x69, 0x73)),
        )
    }

    @Test
    fun `unknown bytes and truncated signature are not recognized`() {
        assertNull(ImageByteProbe.detectFormat("<html>502 Bad Gateway</html>".toByteArray()))
        assertNull(ImageByteProbe.detectFormat(hex(0x89, 0x50, 0x4E, 0x47)))
        assertNull(ImageByteProbe.detectFormat(ByteArray(0)))
    }

    @Test
    fun `transport accepts matching length and skips check when declared absent`() {
        val bytes = hex(0xFF, 0xD8, 0xFF)
        assertTrue(ImageByteProbe.inspectTransport(bytes, 3).ok)
        assertTrue(ImageByteProbe.inspectTransport(bytes, null).ok)
    }

    @Test
    fun `transport rejects empty body and length mismatch`() {
        val empty = ImageByteProbe.inspectTransport(ByteArray(0), null)
        assertTrue(!empty.ok)
        assertTrue(empty.issue is ImageByteProbe.Issue.EmptyBody)

        val mismatch = ImageByteProbe.inspectTransport(hex(0xFF, 0xD8, 0xFF), 10)
        assertTrue(!mismatch.ok)
        val issue = mismatch.issue as ImageByteProbe.Issue.LengthMismatch
        assertEquals(10L, issue.declared)
        assertEquals(3, issue.actual)
    }

    @Test
    fun `payload accepts magic bytes and rejects empty html and unknown`() {
        val jpeg = ImageByteProbe.inspectPayload(hex(0xFF, 0xD8, 0xFF, 0xE0))
        assertTrue(jpeg.ok)
        assertEquals(ImageByteProbe.Format.JPEG, jpeg.format)

        val html = ImageByteProbe.inspectPayload("<html>502</html>".toByteArray())
        assertTrue(!html.ok)
        assertTrue(html.issue is ImageByteProbe.Issue.UnknownFormat)

        val empty = ImageByteProbe.inspectPayload(ByteArray(0))
        assertTrue(!empty.ok)
        assertTrue(empty.issue is ImageByteProbe.Issue.EmptyBody)
    }
}
