package io.legado.app.core.text.layout.pagenum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 汉字数字转换单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单③「零」位正形且无「零十」错形；④≤0 与 >9999 各判 invalid 返空串，
 * 超位阶标 overRange。
 */
class HanNumberTest {

    @Test
    fun `零位处理三组正形`() {
        assertEquals("一百零五", HanNumber.han(105).text)
        assertEquals("一百一十", HanNumber.han(110).text)
        assertEquals("一千零一", HanNumber.han(1001).text)
    }

    @Test
    fun `全位阶范围无零十错形`() {
        for (n in 1..HanNumber.HAN_CAP) {
            val text = HanNumber.han(n).text
            assertFalse("「零十」错形：$n → $text", text.contains("零十"))
            assertFalse("空串：$n", text.isEmpty())
        }
    }

    @Test
    fun `小于等于零判 invalid 返空串`() {
        val zero = HanNumber.han(0)
        assertTrue(zero.invalid)
        assertEquals("", zero.text)
        assertFalse(zero.overRange)

        val neg = HanNumber.han(-7)
        assertTrue(neg.invalid)
        assertEquals("", neg.text)
        assertFalse(neg.overRange)
    }

    @Test
    fun `超 9999 判 invalid 返空串标 overRange`() {
        val over = HanNumber.han(10000)
        assertTrue(over.invalid)
        assertEquals("", over.text)
        assertTrue(over.overRange)
    }

    @Test
    fun `数位正形抽检`() {
        assertEquals("一", HanNumber.han(1).text)
        assertEquals("十", HanNumber.han(10).text)
        assertEquals("十一", HanNumber.han(11).text)
        assertEquals("二十", HanNumber.han(20).text)
        assertEquals("一百", HanNumber.han(100).text)
        assertEquals("一千零一十", HanNumber.han(1010).text)
        assertEquals("一千一百一十", HanNumber.han(1110).text)
    }
}
