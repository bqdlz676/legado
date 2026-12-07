package io.legado.app.core.host.gutterline

/**
 * 每页行数测算结果。
 *
 * linesPerPage：版心高内可容纳的完整行数；
 * lastLineRemainder：排满这些行后版心剩余的像素高度（末行余量）；
 * overflow：给定的正文行数是否超出本页容量。
 */
data class GutterLineStats(
    val linesPerPage: Int,
    val lastLineRemainder: Long,
    val overflow: Boolean
)
