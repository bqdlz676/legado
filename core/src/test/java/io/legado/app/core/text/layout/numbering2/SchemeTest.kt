package io.legado.app.core.text.layout.numbering2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编号体制单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单④未知 scheme 回落 PER_CHAPTER 标 assumed；附已知体制解析与标签映射。
 */
class SchemeTest {

    @Test
    fun `未知 scheme 回落 PER_CHAPTER 标 assumed`() {
        val res = Scheme.parse("随便写的体制")

        assertEquals(Scheme.PER_CHAPTER, res.scheme)
        assertTrue(res.invalid)
        assertTrue(res.assumed)
    }

    @Test
    fun `空名按未知回落 PER_CHAPTER`() {
        val res = Scheme.parse(null)

        assertEquals(Scheme.PER_CHAPTER, res.scheme)
        assertTrue(res.invalid)
        assertTrue(res.assumed)
    }

    @Test
    fun `已知体制解析不留 invalid 与 assumed`() {
        assertEquals(Scheme.PER_CHAPTER, Scheme.parse("章内").scheme)
        assertEquals(Scheme.GLOBAL, Scheme.parse("全书").scheme)
        assertEquals(Scheme.ROMAN_STYLE, Scheme.parse("styled").scheme)

        assertFalse(Scheme.parse("global").invalid)
        assertFalse(Scheme.parse("global").assumed)
    }

    @Test
    fun `体制标签 perChapter global styled`() {
        assertEquals("perChapter", Scheme.tagOf(Scheme.PER_CHAPTER))
        assertEquals("global", Scheme.tagOf(Scheme.GLOBAL))
        assertEquals("styled", Scheme.tagOf(Scheme.ROMAN_STYLE))
    }
}
