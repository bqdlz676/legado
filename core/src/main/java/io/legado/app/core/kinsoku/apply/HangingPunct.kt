package io.legado.app.core.kinsoku.apply

import io.legado.app.core.kinsoku.rule.KinsokuRule

/**
 * 悬挂标点统计：判断断点右侧能否把行首禁则标点探出到行尾外侧（避头点/悬挂处理）。
 */
object HangingPunct {

    /**
     * @return 断点处可悬挂的标点数量：右侧连续落在 noLineStart 的标点个数，最多计 2 个；
     * 超过 2 个的连续标点按排版惯例不再悬挂，剩余仍走禁则避让。
     */
    fun hanging(rule: KinsokuRule, text: String, index: Int): Int {
        if (index < 0 || index >= text.length) return 0 // 越界断点无可悬挂字符
        var count = 0
        var i = index
        val n = text.length
        while (count < 2 && i < n) {
            val cp = text.codePointAt(i)
            if (cp !in rule.noLineStart) break // 遇到非禁则标点即结束连续段
            count++
            i += charCount(cp) // 按码点宽度推进，代理对整体跨过，不拆成两个字符位
        }
        return count
    }

    // 码点占用的 UTF-16 码元数：BMP 为 1，扩展平面代理对为 2。
    private fun charCount(cp: Int): Int = if (cp >= 0x10000) 2 else 1
}
