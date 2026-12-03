package io.legado.app.ui.file

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * [FileSizeFormatFormatter] 纯 JVM 单测：六类边界态 + 单位链逐级进位 + 边界标记 +
 * 保留位闸 + 区域小数点 + 溢出闸。
 *
 * 单位锚点：KB = 1024，MB = 1_048_576，GB = 1_073_741_824，TB = 1_099_511_627_776
 * （锚 `ConvertExtensions.kt:25-27` 与 [FileSizeUnit] 除数表）。
 */
class FileSizeFormatFormatterTest {

    private companion object {
        const val KB: Long = 1024L
        const val MB: Long = 1_048_576L
        const val GB: Long = 1_073_741_824L
        const val TB: Long = 1_099_511_627_776L
        val US: Locale = Locale.US
        val FRANCE: Locale = Locale.FRANCE
    }

    private fun format(bytes: Long, precision: Int = 2, locale: Locale = US) =
        FileSizeFormatFormatter.format(bytes = bytes, precision = precision, locale = locale)

    private fun formatted(result: FileSizeFormatResult): FileSizeFormatResult.Formatted =
        result as FileSizeFormatResult.Formatted

    @Test
    fun `negative bytes rejects InvalidNegativeBytes with original value retained`() {
        val result = format(-1L)
        assertTrue("应为 InvalidNegativeBytes，实得 $result", result is FileSizeFormatResult.InvalidNegativeBytes)
        assertEquals(-1L, (result as FileSizeFormatResult.InvalidNegativeBytes).bytes)
    }

    @Test
    fun `zero bytes returns ZeroBytes determinate state`() {
        val result = format(0L)
        assertTrue("应为 ZeroBytes，实得 $result", result is FileSizeFormatResult.ZeroBytes)
        assertEquals(0L, (result as FileSizeFormatResult.ZeroBytes).bytes)
    }

    @Test
    fun `bytes below KB stays BYTE unit`() {
        val result = formatted(format(512L))
        assertEquals(FileSizeUnit.BYTE, result.unit)
        assertEquals("512 B", result.text)
        assertFalse(result.isExactBoundary)
    }

    @Test
    fun `exact 1024 hits KB boundary with flag true`() {
        val result = formatted(format(KB))
        assertEquals(FileSizeUnit.KILOBYTE, result.unit)
        assertTrue(result.isExactBoundary)
        assertEquals("1 KB", result.text)
    }

    @Test
    fun `non-boundary KB value keeps flag false and renders fraction`() {
        val result = formatted(format(1536L))
        assertEquals(FileSizeUnit.KILOBYTE, result.unit)
        assertFalse(result.isExactBoundary)
        assertEquals("1.5 KB", result.text)
    }

    @Test
    fun `exact MB boundary renders integer MB`() {
        val result = formatted(format(MB))
        assertEquals(FileSizeUnit.MEGABYTE, result.unit)
        assertTrue(result.isExactBoundary)
        assertEquals("1 MB", result.text)
    }

    @Test
    fun `exact GB boundary renders integer GB`() {
        val result = formatted(format(GB))
        assertEquals(FileSizeUnit.GIGABYTE, result.unit)
        assertTrue(result.isExactBoundary)
        assertEquals("1 GB", result.text)
    }

    @Test
    fun `exact TB boundary renders integer TB`() {
        val result = formatted(format(TB))
        assertEquals(FileSizeUnit.TERABYTE, result.unit)
        assertTrue(result.isExactBoundary)
        assertEquals("1 TB", result.text)
    }

    @Test
    fun `integer multiple of MB divisor marks boundary at 2 MB`() {
        val result = formatted(format(2 * MB))
        assertEquals(FileSizeUnit.MEGABYTE, result.unit)
        assertTrue(result.isExactBoundary)
        assertEquals("2 MB", result.text)
    }

    @Test
    fun `precision zero rounds down to integer unit`() {
        val result = formatted(format(1500L, precision = 0))
        assertEquals(FileSizeUnit.KILOBYTE, result.unit)
        assertEquals("1 KB", result.text)
        assertEquals(0, result.precision)
    }

    @Test
    fun `negative precision rejects InvalidPrecision`() {
        val result = format(1024L, precision = -1)
        assertTrue("应为 InvalidPrecision，实得 $result", result is FileSizeFormatResult.InvalidPrecision)
        assertEquals(-1, (result as FileSizeFormatResult.InvalidPrecision).precision)
    }

    @Test
    fun `precision above max rejects InvalidPrecision`() {
        val result = format(1024L, precision = FileSizeFormatFormatter.MAX_PRECISION + 1)
        assertTrue("应为 InvalidPrecision，实得 $result", result is FileSizeFormatResult.InvalidPrecision)
        assertEquals(FileSizeFormatFormatter.MAX_PRECISION + 1,
            (result as FileSizeFormatResult.InvalidPrecision).precision)
    }

    @Test
    fun `bytes beyond TB top unit rejects InvalidUnitOverflow`() {
        val beyondTb = TB * FileSizeFormatFormatter.BASE
        val result = format(beyondTb)
        assertTrue("应为 InvalidUnitOverflow，实得 $result", result is FileSizeFormatResult.InvalidUnitOverflow)
        assertEquals(beyondTb, (result as FileSizeFormatResult.InvalidUnitOverflow).bytes)
    }

    @Test
    fun `Long max value rejects as unit overflow without wrapping`() {
        val result = format(Long.MAX_VALUE)
        assertTrue("应为 InvalidUnitOverflow，实得 $result", result is FileSizeFormatResult.InvalidUnitOverflow)
        assertEquals(Long.MAX_VALUE, (result as FileSizeFormatResult.InvalidUnitOverflow).bytes)
    }

    @Test
    fun `fr locale renders comma decimal separator`() {
        val result = formatted(format(1536L, precision = 1, locale = FRANCE))
        assertEquals("1,5 KB", result.text)
    }

    @Test
    fun `us locale renders dot decimal separator`() {
        val result = formatted(format(1536L, precision = 1, locale = US))
        assertEquals("1.5 KB", result.text)
    }

    @Test
    fun `request object entry matches散参 entry`() {
        val request = FileSizeFormatRequest(bytes = 3 * MB, precision = 2, locale = US)
        val fromRequest = FileSizeFormatFormatter.format(request)
        val fromSpread = format(3 * MB)
        assertEquals(fromSpread, fromRequest)
    }

    @Test
    fun `next divisor after KB steps up to MB divisor`() {
        val next = FileSizeFormatFormatter.nextDivisorAfter(KB)
        assertEquals(MB, next)
    }

    @Test
    fun `next divisor beyond Long range returns null overflow guard`() {
        val overflowing = Long.MAX_VALUE / FileSizeFormatFormatter.BASE + 1
        assertEquals(null, FileSizeFormatFormatter.nextDivisorAfter(overflowing))
    }

    @Test
    fun `invalid overflow member retains bytes and reason`() {
        val state = FileSizeFormatResult.InvalidOverflow(
            bytes = Long.MAX_VALUE,
            reason = "进位阈值再乘 1024 将超出 Long 表示范围，不回绕、不截位",
        )
        assertEquals(Long.MAX_VALUE, state.bytes)
        assertTrue(state.reason.isNotBlank())
    }

    @Test
    fun `one byte below PiB still formats inside TB unit`() {
        val justBelowPiB = TB * FileSizeFormatFormatter.BASE - 1
        val result = formatted(format(justBelowPiB, precision = 2))
        assertEquals(FileSizeUnit.TERABYTE, result.unit)
        assertTrue(result.text.endsWith(" TB"))
    }
}
