package io.legado.app.core.a2.edges2

/**
 * 描边对齐方式：内对齐贴图形内侧、中对齐骑在边界上、外对齐贴图形外侧。
 */
enum class StrokeAlign {
    INSIDE, CENTER, OUTSIDE,
}

/**
 * 描边回执。
 *
 * @param width 生效线宽；非法入参兜底为 1
 * @param outside 是否有分量溢出图形边界
 * @param overflow 向外溢出的距离（内对齐 0、中对齐半宽、外对齐整宽）
 * @param invalid 线宽 ≤0/非有限，或图形边界尺寸非法
 */
data class StrokeResult(
    val width: Double,
    val align: StrokeAlign,
    val outside: Boolean,
    val overflow: Double,
    val invalid: Boolean,
)

/**
 * 描边几何：只算线宽与对齐带出的外溢量，不接画笔样式与颜色。
 */
object Stroke {

    fun outline(
        boundaryW: Double,
        boundaryH: Double,
        width: Double,
        align: StrokeAlign,
    ): StrokeResult {
        val invalid = !width.isFinite() || width <= 0.0 ||
            !boundaryW.isFinite() || boundaryW <= 0.0 ||
            !boundaryH.isFinite() || boundaryH <= 0.0
        val effWidth = if (invalid) 1.0 else width
        // 溢出距离按对齐方式折算：内对齐全部吃在图形内，中对齐内外各半，外对齐整宽在外。
        val outward = when (align) {
            StrokeAlign.INSIDE -> 0.0
            StrokeAlign.CENTER -> effWidth / 2.0
            StrokeAlign.OUTSIDE -> effWidth
        }
        return StrokeResult(
            width = effWidth,
            align = align,
            outside = outward > 0.0,
            overflow = outward,
            invalid = invalid,
        )
    }
}
