package io.legado.app.core.keymap.chord

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

// chord 子包解析/渲染/哈希验收：覆盖三修饰、小写化、畸形回 null、双平台渲染、哈希稳定性
class ChordParserTest {

    @Test
    fun `三修饰组合解析并位正确`() {
        val chord = ChordParser.parse("Ctrl+Shift+K")
        assertEquals(KeyChord.CTRL or KeyChord.SHIFT, chord!!.modifiers)
        assertEquals('k'.code, chord.keyCode)
    }

    @Test
    fun `alt 加数字键解析为数字 ASCII 码`() {
        val chord = ChordParser.parse("alt+1")
        assertEquals(KeyChord.ALT, chord!!.modifiers)
        assertEquals('1'.code, chord.keyCode)
    }

    @Test
    fun `大写键名统一小写化`() {
        val chord = ChordParser.parse("CTRL+SHIFT+T")
        assertEquals(KeyChord.CTRL or KeyChord.SHIFT, chord!!.modifiers)
        assertEquals('t'.code, chord.keyCode)
    }

    @Test
    fun `未知修饰键回 null`() {
        assertNull(ChordParser.parse("super+K"))
    }

    @Test
    fun `空串与纯空白回 null`() {
        assertNull(ChordParser.parse(""))
        assertNull(ChordParser.parse("   "))
    }

    @Test
    fun `连续加号产生空段回 null`() {
        assertNull(ChordParser.parse("Ctrl++K"))
    }

    @Test
    fun `meta 修饰可解析`() {
        val chord = ChordParser.parse("meta+m")
        assertEquals(KeyChord.META, chord!!.modifiers)
        assertEquals('m'.code, chord.keyCode)
    }

    @Test
    fun `PageUp 键名映射固定码`() {
        val chord = ChordParser.parse("Ctrl+PageUp")
        assertEquals(33, chord!!.keyCode)
    }

    @Test
    fun `通用平台按 CTRL ALT SHIFT 顺序渲染`() {
        val chord = KeyChord(KeyChord.CTRL or KeyChord.ALT or KeyChord.SHIFT, 'k'.code)
        assertEquals("Ctrl+Alt+Shift+k", ChordDisplay.render(chord, ChordDisplay.PLATFORM_GENERIC))
    }

    @Test
    fun `mac 平台渲染修饰符号`() {
        val chord = KeyChord(KeyChord.CTRL or KeyChord.ALT or KeyChord.SHIFT, 'k'.code)
        assertEquals("⌃+⌥+⇧+k", ChordDisplay.render(chord, ChordDisplay.PLATFORM_MAC))
    }

    @Test
    fun `哈希同输入同输出且可复现`() {
        val chord = KeyChord(KeyChord.CTRL, 'k'.code)
        assertEquals(ChordHash.of(chord), ChordHash.of(chord))
        assertEquals(ChordHash.of(chord), ChordHash.of(KeyChord(KeyChord.CTRL, 'K'.code)))
    }

    @Test
    fun `不同组合哈希不同`() {
        val left = KeyChord(KeyChord.CTRL, 'k'.code)
        val right = KeyChord(KeyChord.CTRL, 'b'.code)
        assertNotEquals(ChordHash.of(left), ChordHash.of(right))
    }

    @Test
    fun `仅修饰无主键回 null`() {
        assertNull(ChordParser.parse("Ctrl+Shift"))
    }
}
