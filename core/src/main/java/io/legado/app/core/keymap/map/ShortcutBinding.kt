package io.legado.app.core.keymap.map

import io.legado.app.core.keymap.chord.KeyChord

/**
 * 一条快捷键绑定：动作 + 组合 + 启用态；停用项在解析与冲突判定中均被跳过。
 */
data class ShortcutBinding(
    val action: ShortcutAction,
    val chord: KeyChord,
    val enabled: Boolean
)
