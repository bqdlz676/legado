package io.legado.app.core.keymap.defaults

import io.legado.app.core.keymap.chord.ChordDisplay
import io.legado.app.core.keymap.map.ShortcutAction
import io.legado.app.core.keymap.map.ShortcutBinding

/**
 * 绑定报告：逐行输出「动作 组合 状态」，按动作枚举序排列，未绑定的动作不出行。
 */
object BindingReport {

    // 描述：枚举序遍历，命中绑定才成行；状态用启用/停用，组合走通用平台渲染
    fun describe(bindings: List<ShortcutBinding>): List<String> {
        return ShortcutAction.values().sortedBy { it.ordinal }.mapNotNull { action ->
            val binding = bindings.firstOrNull { it.action == action } ?: return@mapNotNull null
            val state = if (binding.enabled) "启用" else "停用"
            val chordText = ChordDisplay.render(binding.chord, ChordDisplay.PLATFORM_GENERIC)
            "${action.name} $chordText $state"
        }
    }
}
