package io.legado.app.core.text.layout.pagenum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 罗马数字转换单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑤减法形四例；⑥≤0 与 >3999 判 invalid 返空串；⑦往返解析回原数。
 */
class RomanTest {

    @Test
    fun `减法形四例正确`() {
        assertEquals("IV", Roman.roman(4).text)
        assertEquals("IX", Roman.roman(9).text)
        assertEquals("XL", Roman.roman(40).text)
        assertEquals("CM", Roman.roman(900).text)
    }

    @Test
    fun `小写形与上限值`() {
        assertEquals("iv", Roman.roman(4, upper = false).text)
        assertEquals("mmmcmxcix", Roman.roman(3999, upper = false).text)
        assertEquals("MMMCMXCIX", Roman.roman(3999).text)
    }

    @Test
    fun `小于等于零与超 3999 判 invalid 返空串`() {
        val zero = Roman.roman(0)
        assertTrue(zero.invalid)
        assertEquals("", zero.text)

        val neg = Roman.roman(-1)
        assertTrue(neg.invalid)
        assertEquals("", neg.text)

        val over = Roman.roman(4000)
        assertTrue(over.invalid)
        assertEquals("", over.text)
    }

    @Test
    fun `往返解析回原数`() {
        val samples = listOf(1, 4, 5, 9, 10, 40, 50, 90, 100, 400, 500, 900, 1000, 111, 2024, 3999)
        for (n in samples) {
            val upper = Roman.roman(n)
            assertEquals("大写往返 $n", n, Roman.parse(upper.text))
            val lower = Roman.roman(n, upper = false)
            assertEquals("小写往返 $n", n, Roman.parse(lower.text))
        }
    }

    @Test
    fun `解析非法字符返 null`() {
        assertNull(Roman.parse(""))
        assertNull(Roman.parse("XYZ"))
    }
}
