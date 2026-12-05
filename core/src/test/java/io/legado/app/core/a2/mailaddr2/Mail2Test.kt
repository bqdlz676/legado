package io.legado.app.core.a2.mailaddr2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * mailaddr2 四件（Model / MailSyntax2 / MailKernel2 / Mail2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：本地部 / 域名拆分；域名小写与 Punycode 形态识别；
 * 非法字符下标留痕；显示名剥离；三态分桶与统计快照对账。
 */
class Mail2Test {

    /** 正例：朴素地址直出，PLAIN。 */
    @Test
    fun plainAddress() {
        val out = MailKernel2.parse("user@example.com")
        assertEquals("user", out.localPart)
        assertEquals("example.com", out.domain)
        assertEquals("example.com", out.lowerDomain)
        assertFalse(out.plusTag)
        assertFalse(out.punycode)
        assertEquals(Mail2Mark2.PLAIN, out.mark)
    }

    /** 正例：尖括号显示名剥离，地址段落位。 */
    @Test
    fun displayNameAngle() {
        val out = MailKernel2.parse("张三 <user@example.com>")
        assertEquals("张三", out.displayName)
        assertEquals("user", out.localPart)
        assertEquals("example.com", out.domain)
    }

    /** 正例：引号显示名剥引号。 */
    @Test
    fun quotedDisplayName() {
        val out = MailKernel2.parse("\"张三\" <user@example.com>")
        assertEquals("张三", out.displayName)
        assertEquals("user@example.com".substringBefore('@'), out.localPart)
    }

    /** 正例：`+` 子标签识别，本地部原样保留。 */
    @Test
    fun plusTag() {
        val out = MailKernel2.parse("user+news@example.com")
        assertEquals("user+news", out.localPart)
        assertTrue(out.plusTag)
    }

    /** 边界：域名转小写形态，本地部大小写保留。 */
    @Test
    fun domainLowercase() {
        val out = MailKernel2.parse("User@EXAMPLE.COM")
        assertEquals("User", out.localPart)
        assertEquals("EXAMPLE.COM", out.domain)
        assertEquals("example.com", out.lowerDomain)
    }

    /** 正例：多级域名完整保留。 */
    @Test
    fun subdomain() {
        val out = MailKernel2.parse("a@b.c.example.com")
        assertEquals("b.c.example.com", out.domain)
        assertEquals("b.c.example.com", out.lowerDomain)
    }

    /** 正例：本地部点 / 下划线 / 连字符合法。 */
    @Test
    fun localAllowedChars() {
        val out = MailKernel2.parse("a.b_c-d@example.com")
        assertEquals("a.b_c-d", out.localPart)
        assertEquals(Mail2Mark2.PLAIN, out.mark)
    }

    /** 边界：单字符本地部合法。 */
    @Test
    fun singleCharLocal() {
        val out = MailKernel2.parse("x@example.com")
        assertEquals("x", out.localPart)
        assertEquals(Mail2Mark2.PLAIN, out.mark)
    }

    /** 正例：xn-- 标签识别为 Punycode 形态，不查 DNS。 */
    @Test
    fun punycodeForm() {
        val out = MailKernel2.parse("user@xn--fsq.com")
        assertTrue(out.punycode)
        assertEquals("xn--fsq.com", out.lowerDomain)
    }

    /** 推定：首尾空白剥离后成功，记 ASSUMED。 */
    @Test
    fun trimmedAssumed() {
        val out = MailKernel2.parse(" user@example.com ")
        assertEquals("user", out.localPart)
        assertEquals(Mail2Mark2.ASSUMED, out.mark)
    }

    /** 钳制：本地部 65 字符越上限，收口到 64，记 CLAMPED。 */
    @Test
    fun clampedLocalTooLong() {
        val local = "a".repeat(65)
        val out = MailKernel2.parse("$local@example.com")
        assertEquals(64, out.localPart?.length)
        assertEquals(Mail2Mark2.CLAMPED, out.mark)
    }

    /** 非法：缺 @ 判 INVALID。 */
    @Test
    fun invalidNoAt() {
        val out = MailKernel2.parse("userexample.com")
        assertEquals(Mail2Mark2.INVALID, out.mark)
        assertNull(out.localPart)
    }

    /** 非法：两个 @ 全部进非法下标留痕，判 INVALID。 */
    @Test
    fun invalidMultipleAt() {
        val out = MailKernel2.parse("a@b@example.com")
        assertEquals(Mail2Mark2.INVALID, out.mark)
        assertEquals(2, out.illegalChars.size)
        assertEquals(1, out.illegalChars[0].index)
        assertEquals('@', out.illegalChars[0].ch)
        assertEquals(3, out.illegalChars[1].index)
    }

    /** 非法：本地部 `#` 进非法下标留痕，判 INVALID。 */
    @Test
    fun invalidIllegalChar() {
        val out = MailKernel2.parse("u#er@example.com")
        assertEquals(Mail2Mark2.INVALID, out.mark)
        assertEquals(1, out.illegalChars.size)
        assertEquals(1, out.illegalChars[0].index)
        assertEquals('#', out.illegalChars[0].ch)
    }

    /** 统计：累加器对账轮次 4 / 有效 3 / 显示名 1 / 子标签 1 / 非法 1；Empty 全零。 */
    @Test
    fun statsRecorderSnapshot() {
        val recorder = Mail2Stats2Recorder()
        recorder.record(MailKernel2.parse("user@example.com"))
        recorder.record(MailKernel2.parse("user+news@example.com"))
        recorder.record(MailKernel2.parse("张三 <user@example.com>"))
        recorder.record(MailKernel2.parse(""))
        val stats = recorder.snapshot()
        assertEquals(4, stats.rounds)
        assertEquals(3, stats.validCount)
        assertEquals(1, stats.displayNameCount)
        assertEquals(1, stats.plusTagCount)
        assertEquals(0, stats.punycodeCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0, Mail2Stats2.Empty.assumedCount)
    }
}
