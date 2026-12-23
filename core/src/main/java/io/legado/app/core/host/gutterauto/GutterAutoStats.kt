package io.legado.app.core.host.gutterauto

/**
 * 四边留白推荐结果。
 *
 * top / bottom：天地头（上下边距），左右方向对称；
 * outer / inner：书口与订口（外大内小）；
 * symmetric：上下是否严格相等（整数口径下差值为 0 即对称）。
 */
data class GutterAutoStats(
    val top: Long,
    val bottom: Long,
    val outer: Long,
    val inner: Long,
    val symmetric: Boolean
)
