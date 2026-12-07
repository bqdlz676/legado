package io.legado.app.core.host.meanderjoin

/**
 * 接头测算结果。
 *
 * jointCount：闭环边饰上段与段相接的接头个数；
 * needsCornerPiece：转角数大于零时是否需配转角件；
 * totalSegments：转角段与直段合计的总段数。
 */
data class MeanderJoinStats(
    val jointCount: Int,
    val needsCornerPiece: Boolean,
    val totalSegments: Int
)
