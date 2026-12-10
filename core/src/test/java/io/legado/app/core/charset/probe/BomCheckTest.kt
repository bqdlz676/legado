package io.legado.app.core.charset.probe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BomCheckTest {

    @Test
    fun `utf8 bom detected`() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte(), 0x41)
        assertEquals("UTF-8", BomCheck.detect(bytes))
    }

    @Test
    fun `utf16le bom detected`() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x41, 0x00)
        assertEquals("UTF-16LE", BomCheck.detect(bytes))
    }

    @Test
    fun `utf16be bom detected`() {
        val bytes = byteArrayOf(0xFE.toByte(), 0xFF.toByte(), 0x00, 0x41)
        assertEquals("UTF-16BE", BomCheck.detect(bytes))
    }

    @Test
    fun `no bom returns null`() {
        assertNull(BomCheck.detect(byteArrayOf(0x41, 0x42, 0x43)))
    }

    @Test
    fun `empty bytes returns null`() {
        assertNull(BomCheck.detect(ByteArray(0)))
    }

    @Test
    fun `utf8 valid ratio full`() {
        val bytes = byteArrayOf(0x48, 0x65, 0x6C, 0x6C, 0x6F) // ASCII 即合法 UTF-8
        assertEquals(1f, Utf8Validator.validRatio(bytes), 0.0001f)
    }

    @Test
    fun `utf8 invalid ratio zero`() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
        assertEquals(0f, Utf8Validator.validRatio(bytes), 0.0001f)
    }

    @Test
    fun `utf8 mixed ratio`() {
        val bytes = byteArrayOf(0x41, 0xFF.toByte())
        assertEquals(0.5f, Utf8Validator.validRatio(bytes), 0.0001f)
    }

    @Test
    fun `utf8 empty ratio zero`() {
        assertEquals(0f, Utf8Validator.validRatio(ByteArray(0)), 0.0001f)
    }

    @Test
    fun `high byte ratio mixed`() {
        val bytes = byteArrayOf(0x41, 0x81.toByte(), 0x42, 0x82.toByte())
        assertEquals(0.5f, BytePattern.highByteRatio(bytes), 0.0001f)
    }

    @Test
    fun `high byte ratio empty`() {
        assertEquals(0f, BytePattern.highByteRatio(ByteArray(0)), 0.0001f)
    }

    @Test
    fun `high byte ratio ascii zero`() {
        assertEquals(0f, BytePattern.highByteRatio(byteArrayOf(0x41, 0x42)), 0.0001f)
    }

    @Test
    fun `sample head clamps to max`() {
        val bytes = ByteArray(64) { (it and 0xFF).toByte() }
        val head = ProbeSample.head(bytes, 16)
        assertEquals(16, head.size)
        assertEquals(bytes[0], head[0])
    }

    @Test
    fun `sample head shorter returns full`() {
        val bytes = byteArrayOf(0x01, 0x02, 0x03)
        val head = ProbeSample.head(bytes, 4096)
        assertEquals(3, head.size)
    }

    @Test
    fun `sample head non positive cap falls back default`() {
        val bytes = ByteArray(10)
        val head = ProbeSample.head(bytes, 0)
        assertEquals(10, head.size)
    }
}
