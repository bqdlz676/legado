package io.legado.app.core.keymap.defaults

import io.legado.app.core.keymap.map.ShortcutAction
import io.legado.app.core.keymap.map.ShortcutBinding

/**
 * 绑定合并：同动作以 override 覆盖 base 并保持 base 位置；override 新增项追加到尾部。
 */
object BindingMerge {

    // 合并：先按 base 顺序替换同动作项，再把 base 没有的新动作按 override 顺序追加尾部
    fun merge(base: List<ShortcutBinding>, override: List<ShortcutBinding>): List<ShortcutBinding> {
        val result = mutableListOf<ShortcutBinding>()
        val covered = mutableSetOf<ShortcutAction>()
        for (item in base) {
            val replacement = override.firstOrNull { it.action == item.action }
            if (replacement != null) {
                result.add(replacement) // 同动作覆盖，位置仍留在 base 原序号
                covered.add(item.action)
            } else {
                result.add(item)
            }
        }
        for (item in override) {
            // 只追加 base 缺失的动作；已覆盖的不再重复进表
            if (item.action !in covered && result.none { it.action == item.action }) {
                result.add(item)
            }
        }
        return result
    }
}
