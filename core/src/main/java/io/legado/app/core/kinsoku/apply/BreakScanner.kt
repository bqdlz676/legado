package io.legado.app.core.kinsoku.apply

import io.legado.app.core.kinsoku.rule.KinsokuRule

/**
 * 断点扫描：按固定宽度生成候选断点，逐点用 BreakProbe 校验，输出合法断点列表。
 */
object BreakScanner {

    /**
     * @param width 每行固定宽度（码元位置步长）；width 非正时返回空列表。
     * @return 合法断点列表，升序排列；不含 0 与文本末尾（首尾断行由页面框架处理）。
     */
    fun scan(rule: KinsokuRule, text: String, width: Int): List<Int> {
        if (width <= 0 || text.isEmpty()) return emptyList()
        val n = text.length
        val result = ArrayList<Int>()
        var pos = width
        while (pos < n) {
            if (BreakProbe.isAllowed(rule, text, pos)) result.add(pos)
            pos += width
        }
        return result
    }
}
