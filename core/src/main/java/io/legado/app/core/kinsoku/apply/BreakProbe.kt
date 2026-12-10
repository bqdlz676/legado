package io.legado.app.core.kinsoku.apply

import io.legado.app.core.kinsoku.rule.KinsokuRule

/**
 * 断点合法性探测：判断 text 在 index 处断开是否符合禁则。
 * index 为断点位置，左侧字为 text[index-1]，右侧字为 text[index]。
 */
object BreakProbe {

    /**
     * @return true 表示该断点合法；index 越界视为允许（端点排除交由扫描器处理）。
     * 左侧码点落在 noLineEnd（行尾禁开括号）或右侧码点落在 noLineStart（行首禁闭标点）时不合法。
     */
    fun isAllowed(rule: KinsokuRule, text: String, index: Int): Boolean {
        if (index < 0 || index >= text.length) return true // 越界断点不参与禁则判定
        val left = leftCodepoint(text, index)
        if (left >= 0 && left in rule.noLineEnd) return false // 开括号滞留行尾，禁止
        val right = text.codePointAt(index)
        if (right in rule.noLineStart) return false // 闭标点落到行首，禁止
        return true
    }

    // 取断点左侧码点；若 index-1 是低代理，则与前一高代理组合成完整码点，避免代理对被拆断。
    private fun leftCodepoint(text: String, index: Int): Int {
        val i = index - 1
        if (i < 0) return -1
        return if (i > 0 && text[i].isLowSurrogate() && text[i - 1].isHighSurrogate()) {
            text.codePointAt(i - 1)
        } else {
            text.codePointAt(i)
        }
    }
}
