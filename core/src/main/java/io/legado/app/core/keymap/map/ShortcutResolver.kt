package io.legado.app.core.keymap.map

import io.legado.app.core.keymap.chord.KeyChord

/**
 * 按键组合到动作的解析器：停用项跳过，多条命中取列表中先出现者，全不命中回 null。
 */
object ShortcutResolver {

    // 解析：入参与绑定都先归一化再比较；按列表顺序遍历，首条启用且匹配者胜出
    fun resolve(bindings: List<ShortcutBinding>, chord: KeyChord): ShortcutAction? {
        val target = chord.normalized()
        for (binding in bindings) {
            if (!binding.enabled) continue // 停用绑定不参与命中，即使组合相同也不抢键
            if (binding.chord.normalized() == target) return binding.action
        }
        return null // 没有任何启用绑定匹配，回 null 交由上层给兜底反馈
    }
}
