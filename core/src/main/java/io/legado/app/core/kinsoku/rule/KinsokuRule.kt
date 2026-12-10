package io.legado.app.core.kinsoku.rule

/**
 * 禁则集合：码点 Int 集合。
 * @property noLineStart 禁止出现在下一行行首的码点（闭标点、省略号、破折号等）
 * @property noLineEnd 禁止滞留在上一行行尾的码点（开括号等）
 */
data class KinsokuRule(
    val noLineStart: Set<Int>,
    val noLineEnd: Set<Int>
)
