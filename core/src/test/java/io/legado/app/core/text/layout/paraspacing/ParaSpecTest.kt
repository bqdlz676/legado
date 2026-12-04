package io.legado.app.core.text.layout.paraspacing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 段落规格单测：未知体裁回落散文、负段距钳零、负缩进归零、段距超上限压顶。纯 JVM 夹具。
 */
class ParaSpecTest {

    // ① 未知 kind：判 invalid 归 PROSE 标 assumed；四类名忽略大小写原样认下。
    @Test
    fun `unknown kind judges invalid falls back to prose with assumed`() {
        val unknown = ParaSpec.of("ESSAY", 1, 2, firstLineOnly = true)
        assertTrue(unknown.invalid)
        assertTrue(unknown.assumed)
        assertEquals(ParaKind.PROSE, unknown.kind)

        val verse = ParaSpec.of("verse", 1, 2, firstLineOnly = false)
        assertFalse(verse.invalid)
        assertFalse(verse.assumed)
        assertEquals(ParaKind.VERSE, verse.kind)
    }

    // ② gapLines <0：判 invalid 钳 0 标 clamped；合法正值原样生效。
    @Test
    fun `negative gap clamps to zero with clamped`() {
        val negative = ParaSpec.of("PROSE", -3, 2, firstLineOnly = true)
        assertTrue(negative.invalid)
        assertTrue(negative.clamped)
        assertEquals(0, negative.gapLines)

        val valid = ParaSpec.of("PROSE", 1, 2, firstLineOnly = true)
        assertFalse(valid.clamped)
        assertEquals(1, valid.gapLines)
    }

    // ③ indentChars <0：判 invalid 归 0。
    @Test
    fun `negative indent falls back to zero`() {
        val negative = ParaSpec.of("PROSE", 1, -2, firstLineOnly = true)
        assertTrue(negative.invalid)
        assertEquals(0, negative.indentChars)
    }

    // ④ gapLines 超上限：标 tooAiry 并压到 MAX_GAP_LINES；不判 invalid。
    @Test
    fun `gap over cap marked tooAiry and clamped to cap`() {
        val airy = ParaSpec.of("PROSE", 9, 2, firstLineOnly = true)
        assertTrue(airy.tooAiry)
        assertFalse(airy.invalid)
        assertEquals(ParaSpec.MAX_GAP_LINES, airy.gapLines)
    }
}
