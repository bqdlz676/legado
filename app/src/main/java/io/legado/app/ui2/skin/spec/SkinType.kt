package io.legado.app.ui2.skin.spec

/**
 * 字体阶梯：字族标识、字号缩放、行高、字距与字重。
 *
 * @property fontFamilyRes 字族资源标识（资源名或样式 key，由渲染层解析）；空串回落系统默认字族。
 * @property scale 字号整体缩放，1f 为基准。
 * @property lineHeight 行高倍率。
 * @property letterSpacing 字距（em 语义）。
 * @property displayWeight 标题字重（100..900）。
 * @property bodyWeight 正文字重（100..900）。
 */
data class SkinType(
    val fontFamilyRes: String,
    val scale: Float,
    val lineHeight: Float,
    val letterSpacing: Float,
    val displayWeight: Int,
    val bodyWeight: Int,
)
