package io.legado.app.core.host.rulefield

/**
 * 栏位测算结果。
 *
 * columnCount：排下的栏数；remainder：末栏之后的余宽；
 * nominalColWidth：输入名义栏宽；gutter：输入栏距；
 * halfGutter：栏距的整数一半（整除截断）；
 * needEvenlyDistribute：余宽是否超过栏距一半，需把余宽均摊到各栏。
 */
data class RuleFieldStats(
    val columnCount: Int,
    val remainder: Long,
    val nominalColWidth: Long,
    val gutter: Long,
    val halfGutter: Long,
    val needEvenlyDistribute: Boolean
)
