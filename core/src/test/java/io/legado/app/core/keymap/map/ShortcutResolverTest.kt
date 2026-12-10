package io.legado.app.core.keymap.map

import io.legado.app.core.keymap.chord.KeyChord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// map 子包解析/冲突验收：停用跳过、先出现优先、未命中回 null、冲突去重与稳定排序
class ShortcutResolverTest {

    private fun binding(action: ShortcutAction, modifiers: Int, code: Int, enabled: Boolean = true) =
        ShortcutBinding(action, KeyChord(modifiers, code), enabled)

    @Test
    fun `命中启用绑定返回动作`() {
        val bindings = listOf(binding(ShortcutAction.SEARCH, KeyChord.CTRL, 'f'.code))
        assertEquals(
            ShortcutAction.SEARCH,
            ShortcutResolver.resolve(bindings, KeyChord(KeyChord.CTRL, 'f'.code))
        )
    }

    @Test
    fun `停用绑定被跳过`() {
        val bindings = listOf(binding(ShortcutAction.SEARCH, KeyChord.CTRL, 'f'.code, enabled = false))
        assertNull(ShortcutResolver.resolve(bindings, KeyChord(KeyChord.CTRL, 'f'.code)))
    }

    @Test
    fun `多条命中取列表先出现者`() {
        val bindings = listOf(
            binding(ShortcutAction.TOC, KeyChord.CTRL, 't'.code),
            binding(ShortcutAction.MENU, KeyChord.CTRL, 't'.code)
        )
        assertEquals(
            ShortcutAction.TOC,
            ShortcutResolver.resolve(bindings, KeyChord(KeyChord.CTRL, 't'.code))
        )
    }

    @Test
    fun `全不命中回 null`() {
        val bindings = listOf(binding(ShortcutAction.SEARCH, KeyChord.CTRL, 'f'.code))
        assertNull(ShortcutResolver.resolve(bindings, KeyChord(KeyChord.ALT, 'x'.code)))
    }

    @Test
    fun `空列表解析回 null`() {
        assertNull(ShortcutResolver.resolve(emptyList(), KeyChord(0, 'a'.code)))
    }

    @Test
    fun `入参大写键码归一化后仍命中`() {
        val bindings = listOf(binding(ShortcutAction.BOOKMARK, KeyChord.CTRL, 'b'.code))
        assertEquals(
            ShortcutAction.BOOKMARK,
            ShortcutResolver.resolve(bindings, KeyChord(KeyChord.CTRL, 'B'.code))
        )
    }

    @Test
    fun `同组合不同动作记为冲突`() {
        val bindings = listOf(
            binding(ShortcutAction.TOC, KeyChord.CTRL, 't'.code),
            binding(ShortcutAction.MENU, KeyChord.CTRL, 't'.code)
        )
        val conflicts = ShortcutConflict.detect(bindings)
        assertEquals(1, conflicts.size)
        assertEquals(ShortcutAction.TOC to ShortcutAction.MENU, conflicts.first())
    }

    @Test
    fun `冲突结果去重`() {
        val bindings = listOf(
            binding(ShortcutAction.TOC, KeyChord.CTRL, 't'.code),
            binding(ShortcutAction.MENU, KeyChord.CTRL, 't'.code),
            binding(ShortcutAction.TOC, KeyChord.CTRL, 't'.code)
        )
        assertEquals(1, ShortcutConflict.detect(bindings).size)
    }

    @Test
    fun `同动作重复绑定不算冲突`() {
        val bindings = listOf(
            binding(ShortcutAction.TOC, KeyChord.CTRL, 't'.code),
            binding(ShortcutAction.TOC, KeyChord.CTRL, 't'.code)
        )
        assertTrue(ShortcutConflict.detect(bindings).isEmpty())
    }

    @Test
    fun `停用绑定不参与冲突判定`() {
        val bindings = listOf(
            binding(ShortcutAction.TOC, KeyChord.CTRL, 't'.code),
            binding(ShortcutAction.MENU, KeyChord.CTRL, 't'.code, enabled = false)
        )
        assertTrue(ShortcutConflict.detect(bindings).isEmpty())
    }

    @Test
    fun `冲突对按动作枚举序排列`() {
        val bindings = listOf(
            binding(ShortcutAction.MENU, KeyChord.CTRL, 'q'.code),
            binding(ShortcutAction.TOC, KeyChord.CTRL, 'q'.code)
        )
        assertEquals(ShortcutAction.TOC to ShortcutAction.MENU, ShortcutConflict.detect(bindings).first())
    }

    @Test
    fun `空列表冲突检测为空`() {
        assertTrue(ShortcutConflict.detect(emptyList()).isEmpty())
    }
}
