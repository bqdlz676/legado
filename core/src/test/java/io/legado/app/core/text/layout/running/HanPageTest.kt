package io.legado.app.core.text.layout.running

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 汉字页码单测：数位读法、非法入参、超上限回落数字、纯函数幂等。纯 JVM 夹具。
 */
class HanPageTest {

    // ⑨ 一位 / 十位 / 百位例：1→一、10→十、11→十一、20→二十、21→二十一、100→一百。
    @Test
    fun `converts digits tens and hundreds to han numerals`() {
        assertEquals("一", HanPage.hanPage(1).text)
        assertEquals("十", HanPage.hanPage(10).text)
        assertEquals("十一", HanPage.hanPage(11).text)
        assertEquals("二十", HanPage.hanPage(20).text)
        assertEquals("二十一", HanPage.hanPage(21).text)
        assertEquals("一百", HanPage.hanPage(100).text)
    }

    // ⑩ n ≤0：返空串判 invalid；超上限标 overCap 只留数字；同一 n 两次逐字相同。
    @Test
    fun `nonpositive invalid and over cap falls back to digits`() {
        val zero = HanPage.hanPage(0)
        assertTrue(zero.invalid)
        assertEquals("", zero.text)

        val negative = HanPage.hanPage(-3)
        assertTrue(negative.invalid)
        assertEquals("", negative.text)

        val over = HanPage.hanPage(10000)
        assertTrue(over.overCap)
        assertFalse(over.invalid)
        assertEquals("10000", over.text)

        // 纯函数：同 n 两次调用逐字相同。
        assertEquals(HanPage.hanPage(21).text, HanPage.hanPage(21).text)
        assertEquals(HanPage.hanPage(100).text, HanPage.hanPage(100).text)
    }
}
