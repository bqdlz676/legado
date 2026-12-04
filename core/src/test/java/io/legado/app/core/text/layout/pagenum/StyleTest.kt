package io.legado.app.core.text.layout.pagenum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 体例解析与回落回执单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①未知体例回落 HAN 标 assumed；②罗马超 3999 回落 ARABIC 标 romanOverflow。
 */
class StyleTest {

    @Test
    fun `未知体例判 invalid 回落 HAN 标 assumed`() {
        val result = Style.parse("cjk-mystery")

        assertEquals(Style.HAN, result.style)
        assertTrue(result.invalid)
        assertTrue(result.assumed)
        assertFalse(result.romanOverflow)
    }

    @Test
    fun `空名与已知体例解析不带回落标记`() {
        assertTrue(Style.parse(null).assumed)
        assertEquals(Style.ARABIC, Style.parse("arabic").style)
        assertEquals(Style.ROMAN_UPPER, Style.parse("roman").style)
        assertEquals(Style.ROMAN_LOWER, Style.parse("roman_lower").style)
    }

    @Test
    fun `ROMAN 超 3999 判 invalid 回落 ARABIC 标 romanOverflow`() {
        val result = Style.resolve(Style.ROMAN_UPPER, 4000)

        assertEquals(Style.ARABIC, result.style)
        assertTrue(result.invalid)
        assertTrue(result.romanOverflow)
        assertFalse(result.assumed)
    }

    @Test
    fun `罗马上限内不回落`() {
        val upper = Style.resolve(Style.ROMAN_UPPER, 3999)
        assertEquals(Style.ROMAN_UPPER, upper.style)
        assertFalse(upper.invalid)
        assertFalse(upper.romanOverflow)

        val lower = Style.resolve(Style.ROMAN_LOWER, 1)
        assertEquals(Style.ROMAN_LOWER, lower.style)
        assertFalse(lower.invalid)
    }
}
