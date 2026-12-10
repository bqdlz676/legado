package io.legado.app.core.keymap.defaults

import io.legado.app.core.keymap.chord.KeyChord
import io.legado.app.core.keymap.map.ShortcutAction
import io.legado.app.core.keymap.map.ShortcutBinding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// defaults 子包合并/兜底/报告验收：覆盖保序、追加尾部、空表兜底、报告行数与枚举序
class BindingMergeTest {

    private fun binding(action: ShortcutAction, modifiers: Int, code: Int, enabled: Boolean = true) =
        ShortcutBinding(action, KeyChord(modifiers, code), enabled)

    @Test
    fun `同动作覆盖且保持 base 顺序`() {
        val base = listOf(
            binding(ShortcutAction.TOC, KeyChord.CTRL, 't'.code),
            binding(ShortcutAction.SEARCH, KeyChord.CTRL, 'f'.code)
        )
        val override = listOf(binding(ShortcutAction.SEARCH, KeyChord.ALT, 's'.code))
        val merged = BindingMerge.merge(base, override)
        assertEquals(2, merged.size)
        assertEquals(ShortcutAction.TOC, merged[0].action)
        assertEquals(KeyChord.ALT, merged[1].chord.modifiers)
    }

    @Test
    fun `override 新增动作追加尾部`() {
        val base = listOf(binding(ShortcutAction.TOC, KeyChord.CTRL, 't'.code))
        val override = listOf(binding(ShortcutAction.MENU, KeyChord.CTRL, 'm'.code))
        val merged = BindingMerge.merge(base, override)
        assertEquals(2, merged.size)
        assertEquals(ShortcutAction.MENU, merged[1].action)
    }

    @Test
    fun `合并后动作不重复`() {
        val base = listOf(binding(ShortcutAction.TOC, KeyChord.CTRL, 't'.code))
        val override = listOf(binding(ShortcutAction.TOC, KeyChord.ALT, 't'.code))
        val merged = BindingMerge.merge(base, override)
        assertEquals(1, merged.size)
    }

    @Test
    fun `空表兜底回出厂默认`() {
        val fallback = BindingFallback.ensure(emptyList())
        assertEquals(DefaultBindings.of().size, fallback.size)
    }

    @Test
    fun `非空表原样透传`() {
        val bindings = listOf(binding(ShortcutAction.MENU, KeyChord.CTRL, 'm'.code))
        assertEquals(bindings, BindingFallback.ensure(bindings))
    }

    @Test
    fun `默认报告八行`() {
        val report = BindingReport.describe(DefaultBindings.of())
        assertEquals(8, report.size)
    }

    @Test
    fun `报告行含动作名组合与状态`() {
        val bindings = listOf(binding(ShortcutAction.SEARCH, KeyChord.CTRL, 'f'.code))
        val line = BindingReport.describe(bindings).first()
        assertTrue(line.startsWith("SEARCH"))
        assertTrue(line.contains("Ctrl+f"))
        assertTrue(line.contains("启用"))
    }

    @Test
    fun `停用动作报告状态为停用`() {
        val bindings = listOf(binding(ShortcutAction.NIGHT, KeyChord.CTRL, 'n'.code, enabled = false))
        assertTrue(BindingReport.describe(bindings).first().contains("停用"))
    }

    @Test
    fun `报告按枚举序输出`() {
        val bindings = listOf(
            binding(ShortcutAction.MENU, KeyChord.CTRL, 'm'.code),
            binding(ShortcutAction.TOC, KeyChord.CTRL, 't'.code)
        )
        val report = BindingReport.describe(bindings)
        assertEquals(ShortcutAction.TOC.name, report[0].substringBefore(' '))
        assertEquals(ShortcutAction.MENU.name, report[1].substringBefore(' '))
    }

    @Test
    fun `未绑定动作不出报告行`() {
        val report = BindingReport.describe(listOf(binding(ShortcutAction.MENU, KeyChord.CTRL, 'm'.code)))
        assertEquals(1, report.size)
    }

    @Test
    fun `兜底默认项全部启用`() {
        assertTrue(BindingFallback.ensure(emptyList()).all { it.enabled })
    }

    @Test
    fun `override 多新增依次追加尾部`() {
        val base = listOf(binding(ShortcutAction.TOC, KeyChord.CTRL, 't'.code))
        val override = listOf(
            binding(ShortcutAction.MENU, KeyChord.CTRL, 'm'.code),
            binding(ShortcutAction.NIGHT, KeyChord.CTRL, 'n'.code)
        )
        val merged = BindingMerge.merge(base, override)
        assertEquals(3, merged.size)
        assertEquals(ShortcutAction.NIGHT, merged[2].action)
    }
}
