package io.legado.app.core.a2.phone2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * phone2 四件（Model / PhoneDigits2 / PhoneKernel2 / Phone2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：数字抽取与分隔符剥离；国家码前缀分隔；分机标记切出；
 * 长度校验与非法下标留痕；尾号掩码；三态分桶与统计快照对账。
 */
class Phone2Test {

    /** 正例：11 位国内手机号直出，无国家码无分机，PLAIN。 */
    @Test
    fun plainMobile() {
        val out = PhoneKernel2.parse("13812345678")
        assertEquals("13812345678", out.nationalNumber)
        assertNull(out.countryCode)
        assertNull(out.extension)
        assertEquals("138****5678", out.masked)
        assertEquals(Phone2Mark2.PLAIN, out.mark)
    }

    /** 正例：加号国家码 +86 分隔，国内号落位。 */
    @Test
    fun countryCodePlus() {
        val out = PhoneKernel2.parse("+86 138-1234-5678")
        assertEquals("86", out.countryCode)
        assertEquals("13812345678", out.nationalNumber)
        assertNull(out.extension)
        assertEquals(Phone2Mark2.PLAIN, out.mark)
    }

    /** 推定：00 前缀按国际长途推定，国家码仍识别为 86，记 ASSUMED。 */
    @Test
    fun countryCodeZeroZero() {
        val out = PhoneKernel2.parse("0086 13812345678")
        assertEquals("86", out.countryCode)
        assertEquals("13812345678", out.nationalNumber)
        assertEquals(Phone2Mark2.ASSUMED, out.mark)
    }

    /** 正例：分机号按分号切出。 */
    @Test
    fun extensionSemicolon() {
        val out = PhoneKernel2.parse("+8613812345678;1234")
        assertEquals("86", out.countryCode)
        assertEquals("13812345678", out.nationalNumber)
        assertEquals("1234", out.extension)
    }

    /** 正例：中文「分机」标记切出。 */
    @Test
    fun extensionChinese() {
        val out = PhoneKernel2.parse("13812345678 分机 22")
        assertEquals("13812345678", out.nationalNumber)
        assertEquals("22", out.extension)
    }

    /** 正例：ext 英文标记切出。 */
    @Test
    fun extensionExtMarker() {
        val out = PhoneKernel2.parse("13812345678 ext 9")
        assertEquals("13812345678", out.nationalNumber)
        assertEquals("9", out.extension)
    }

    /** 边界：尾号掩码前 3 后 4，中间 4 个星号。 */
    @Test
    fun maskedTailFormat() {
        val out = PhoneKernel2.parse("13812345678")
        assertEquals("138****5678", out.masked)
    }

    /** 边界：7 位本地号在合法区间内，PLAIN。 */
    @Test
    fun boundaryShortLocal() {
        val out = PhoneKernel2.parse("1234567")
        assertEquals("1234567", out.nationalNumber)
        assertEquals(Phone2Mark2.PLAIN, out.mark)
    }

    /** 正例：括号与空格格式剥离后数字落位。 */
    @Test
    fun parenthesisFormatting() {
        val out = PhoneKernel2.parse("(010) 12345678")
        assertEquals("01012345678", out.nationalNumber)
        assertEquals(Phone2Mark2.PLAIN, out.mark)
    }

    /** 推定：首尾空白剥离后成功，记 ASSUMED。 */
    @Test
    fun trimmedInputAssumed() {
        val out = PhoneKernel2.parse(" 13812345678 ")
        assertEquals("13812345678", out.nationalNumber)
        assertEquals(Phone2Mark2.ASSUMED, out.mark)
    }

    /** 钳制：18 位总位数越出 15 上限，收口到 15 位，记 CLAMPED。 */
    @Test
    fun clampedOverlongDigits() {
        val out = PhoneKernel2.parse("123456789012345678")
        assertEquals(15, out.nationalNumber?.length)
        assertEquals("123456789012345", out.nationalNumber)
        assertEquals(Phone2Mark2.CLAMPED, out.mark)
    }

    /** 非法：空串判 INVALID。 */
    @Test
    fun blankInvalid() {
        val out = PhoneKernel2.parse("")
        assertEquals(Phone2Mark2.INVALID, out.mark)
        assertNull(out.nationalNumber)
    }

    /** 非法：字母 `abc` 进非法下标留痕，判 INVALID。 */
    @Test
    fun illegalLettersInvalid() {
        val out = PhoneKernel2.parse("138-abc-5678")
        assertEquals(Phone2Mark2.INVALID, out.mark)
        assertEquals(3, out.illegalChars.size)
        assertEquals(4, out.illegalChars[0].index)
        assertEquals('a', out.illegalChars[0].ch)
        assertEquals(5, out.illegalChars[1].index)
        assertEquals('b', out.illegalChars[1].ch)
        assertEquals(6, out.illegalChars[2].index)
        assertEquals('c', out.illegalChars[2].ch)
    }

    /** 非法：整串只有分隔符、无数字，判 INVALID。 */
    @Test
    fun noDigitsInvalid() {
        val out = PhoneKernel2.parse("---")
        assertEquals(Phone2Mark2.INVALID, out.mark)
        assertNull(out.nationalNumber)
    }

    /** 统计：累加器对账轮次 4 / 有效 3 / 国家码 1 / 分机 1 / 非法 1；Empty 全零。 */
    @Test
    fun statsRecorderSnapshot() {
        val recorder = Phone2Stats2Recorder()
        recorder.record(PhoneKernel2.parse("13812345678"))
        recorder.record(PhoneKernel2.parse("+86 13812345678"))
        recorder.record(PhoneKernel2.parse("13812345678;1234"))
        recorder.record(PhoneKernel2.parse(""))
        val stats = recorder.snapshot()
        assertEquals(4, stats.rounds)
        assertEquals(3, stats.validCount)
        assertEquals(1, stats.countryCodeCount)
        assertEquals(1, stats.extensionCount)
        assertEquals(3, stats.maskedCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0, Phone2Stats2.Empty.assumedCount)
    }
}
