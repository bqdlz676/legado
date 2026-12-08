package io.legado.app.core.keymap.map

/**
 * 冲突检测：同一组合绑定到不同动作即冲突；结果去重，并按动作枚举序稳定输出。
 */
object ShortcutConflict {

    // 检测：仅启用绑定参与；同动作重复绑定不算冲突；成对结果去重后按序排列
    fun detect(bindings: List<ShortcutBinding>): List<Pair<ShortcutAction, ShortcutAction>> {
        val active = bindings.filter { it.enabled }
        val pairs = mutableListOf<Pair<ShortcutAction, ShortcutAction>>()
        for (i in active.indices) {
            for (j in i + 1 until active.size) {
                val left = active[i]
                val right = active[j]
                if (left.chord.normalized() != right.chord.normalized()) continue
                if (left.action == right.action) continue // 同动作多绑不构成抢键冲突
                val ordered = if (left.action.ordinal < right.action.ordinal) {
                    left.action to right.action
                } else {
                    right.action to left.action
                }
                if (!pairs.contains(ordered)) pairs.add(ordered) // 双向同一冲突只保留一条
            }
        }
        pairs.sortBy { it.first.ordinal * 100 + it.second.ordinal } // 按枚举序稳定排序
        return pairs
    }
}
