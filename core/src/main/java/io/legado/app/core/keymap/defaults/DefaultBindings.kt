package io.legado.app.core.keymap.defaults

import io.legado.app.core.keymap.chord.KeyChord
import io.legado.app.core.keymap.map.ShortcutAction
import io.legado.app.core.keymap.map.ShortcutBinding

/**
 * 八个动作的出厂默认组合：翻页走 PageUp/PageDown 固定码，其余走 Ctrl+字母，全部启用。
 */
object DefaultBindings {

    // 出厂表：动作顺序跟随枚举序；翻页键无修饰，功能键带 Ctrl，避免与打字输入撞键
    fun of(): List<ShortcutBinding> = listOf(
        ShortcutBinding(ShortcutAction.NEXT_PAGE, KeyChord(0, 34), true),       // PageDown
        ShortcutBinding(ShortcutAction.PREV_PAGE, KeyChord(0, 33), true),       // PageUp
        ShortcutBinding(ShortcutAction.TOC, KeyChord(KeyChord.CTRL, 't'.code), true),
        ShortcutBinding(ShortcutAction.BOOKMARK, KeyChord(KeyChord.CTRL, 'b'.code), true),
        ShortcutBinding(ShortcutAction.SEARCH, KeyChord(KeyChord.CTRL, 'f'.code), true),
        ShortcutBinding(ShortcutAction.THEME, KeyChord(KeyChord.CTRL, 'g'.code), true),
        ShortcutBinding(ShortcutAction.NIGHT, KeyChord(KeyChord.CTRL, 'n'.code), true),
        ShortcutBinding(ShortcutAction.MENU, KeyChord(KeyChord.CTRL, 'm'.code), true)
    )
}
