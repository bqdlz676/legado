package io.legado.app.core.privacyveil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PrivacyVeiler] 阅读隐私遮蔽单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：空白源串、会话过期、空白遮蔽符、负保留量、头尾超长均显式分流；
 * 正常态头尾原样保留、中段遮蔽；空输入与极端保留量逐条覆盖。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class PrivacyVeilerTest {

    /** 夹具快捷发起遮蔽，会话默认 10000 毫秒截止，当前 5000 毫秒。 */
    private fun veil(
        raw: String,
        keepHead: Int = 0,
        keepTail: Int = 0,
        mask: Char = '*',
        activeUntilMs: Long = 10_000,
        atMs: Long = 5_000,
    ) = PrivacyVeiler.veil(raw, keepHead, keepTail, mask, activeUntilMs, atMs)

    @Test
    fun `中段被遮蔽头尾原样保留`() {
        // 红点：头尾取错区间，或遮蔽长度算成整串。
        val result = veil("LegadoReader", keepHead = 3, keepTail = 2)
        assertTrue(result is PrivacyVeilResult.Masked)
        val masked = result as PrivacyVeilResult.Masked
        assertEquals("Leg*******er", masked.output)
        assertEquals(3, masked.keptHead)
        assertEquals(2, masked.keptTail)
        assertEquals(5_000, masked.atMs)
    }

    @Test
    fun `空串分流 SourceBlank`() {
        // 红点：空串走进遮蔽分支产出空展示串，上层无因可溯。
        val result = veil("")
        assertTrue(result is PrivacyVeilResult.SourceBlank)
        assertTrue((result as PrivacyVeilResult.SourceBlank).reason.isNotBlank())
    }

    @Test
    fun `全空白串分流 SourceBlank`() {
        // 红点：纯空白串被当成正常原文做中段遮蔽。
        val result = veil("   ")
        assertTrue(result is PrivacyVeilResult.SourceBlank)
        assertTrue((result as PrivacyVeilResult.SourceBlank).reason.isNotBlank())
    }

    @Test
    fun `会话到期时刻等号边界分流 SessionExpired`() {
        // 红点：atMs == activeUntilMs 仍放行遮蔽，过期口径漏边界。
        val result = veil("LegadoReader", keepHead = 3, atMs = 10_000)
        assertTrue(result is PrivacyVeilResult.SessionExpired)
        assertTrue((result as PrivacyVeilResult.SessionExpired).reason.isNotBlank())
    }

    @Test
    fun `会话过期之后分流 SessionExpired`() {
        // 红点：晚于截止时刻仍返回遮蔽结果。
        val result = veil("LegadoReader", keepHead = 3, atMs = 10_001)
        assertTrue(result is PrivacyVeilResult.SessionExpired)
        assertTrue((result as PrivacyVeilResult.SessionExpired).reason.isNotBlank())
    }

    @Test
    fun `空白遮蔽符分流 MaskInvalid`() {
        // 红点：空格遮蔽符混进结果，遮蔽串与原文无法区分。
        val result = veil("LegadoReader", keepHead = 3, mask = ' ')
        assertTrue(result is PrivacyVeilResult.MaskInvalid)
        assertTrue((result as PrivacyVeilResult.MaskInvalid).reason.isNotBlank())
    }

    @Test
    fun `负头部保留量分流 SpanInvalid`() {
        // 红点：负 head 未拦截，substring 区间反转。
        val result = veil("LegadoReader", keepHead = -1, keepTail = 2)
        assertTrue(result is PrivacyVeilResult.SpanInvalid)
        assertTrue((result as PrivacyVeilResult.SpanInvalid).reason.isNotBlank())
    }

    @Test
    fun `负尾部保留量分流 SpanInvalid`() {
        // 红点：负 tail 未拦截，尾部截取位置越界。
        val result = veil("LegadoReader", keepHead = 3, keepTail = -1)
        assertTrue(result is PrivacyVeilResult.SpanInvalid)
        assertTrue((result as PrivacyVeilResult.SpanInvalid).reason.isNotBlank())
    }

    @Test
    fun `头尾保留量之和超长按 SpanInvalid`() {
        // 红点：head+tail 超长度仍拼接，遮蔽段长度算成负值。
        val result = veil("abcd", keepHead = 3, keepTail = 2)
        assertTrue(result is PrivacyVeilResult.SpanInvalid)
        assertTrue((result as PrivacyVeilResult.SpanInvalid).reason.isNotBlank())
    }

    @Test
    fun `极端值头尾全不保留整串遮蔽`() {
        // 红点：0/0 边界漏留头尾判断，产出非整串遮蔽。
        val result = veil("LegadoReader", keepHead = 0, keepTail = 0)
        val masked = result as PrivacyVeilResult.Masked
        assertEquals("************", masked.output)
        assertEquals(0, masked.keptHead)
        assertEquals(0, masked.keptTail)
    }

    @Test
    fun `极端值头部全留尾部不保留无遮蔽段`() {
        // 红点：head 取满整串时尾部区间错位，结果短于原文。
        val result = veil("LegadoReader", keepHead = 12, keepTail = 0)
        val masked = result as PrivacyVeilResult.Masked
        assertEquals("LegadoReader", masked.output)
    }

    @Test
    fun `同输入两次调用结果逐字一致`() {
        // 红点：遮蔽段拼接含不确定遍历，两次输出不等。
        val first = veil("LegadoReader", keepHead = 3, keepTail = 2)
        val second = veil("LegadoReader", keepHead = 3, keepTail = 2)
        assertEquals(first, second)
    }
}
