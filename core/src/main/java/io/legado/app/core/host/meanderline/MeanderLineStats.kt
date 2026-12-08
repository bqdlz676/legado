package io.legado.app.core.host.meanderline

/**
 * 线排测算结果。
 *
 * unitCount：边宽内可容纳的完整回纹单元个数；
 * lastRemainder：排满这些单元后边宽剩余的像素（末单元余宽）；
 * needHalfUnit：余宽达到半个单元边长时，是否需补半单元收口。
 */
data class MeanderLineStats(
    val unitCount: Int,
    val lastRemainder: Long,
    val needHalfUnit: Boolean
)
