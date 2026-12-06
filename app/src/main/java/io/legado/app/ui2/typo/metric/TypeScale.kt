package io.legado.app.ui2.typo.metric

import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 排印层级：标题 / 正文 / 题注 / 夹注 / 夹批眉批。
 * [Rubric] 即夹批、眉批等随文小注，字号最小。
 */
enum class TypeKind { Title, Body, Caption, Annotation, Rubric }

/** 各层级基准字号（sp），自上而下单调递减：Title > Body > Caption > Annotation > Rubric。 */
private val baseFontSp: Map<TypeKind, Float> = mapOf(
    TypeKind.Title to 18f,
    TypeKind.Body to 16f,
    TypeKind.Caption to 13f,
    TypeKind.Annotation to 11f,
    TypeKind.Rubric to 10f,
)

/** 各层级首行缩进（em）：仅正文缩进两字符，其余层级顶格。 */
private val indentEm: Map<TypeKind, Float> = mapOf(
    TypeKind.Title to 0f,
    TypeKind.Body to 2f,
    TypeKind.Caption to 0f,
    TypeKind.Annotation to 0f,
    TypeKind.Rubric to 0f,
)

/** 各层级版心左右边距（dp）：标题正文舒展，注类收窄。 */
private val marginDp: Map<TypeKind, Float> = mapOf(
    TypeKind.Title to 18f,
    TypeKind.Body to 18f,
    TypeKind.Caption to 14f,
    TypeKind.Annotation to 14f,
    TypeKind.Rubric to 14f,
)

/** 字号缩放合法区间：下限防肉眼不可读，上限防 1.6 倍以上溢出屏宽。 */
private const val SCALE_MIN = 0.5f
private const val SCALE_MAX = 1.6f

/**
 * 按层级取一套 [TypeMetrics]。行高倍率与字距一律来自皮肤 [SkinSpec.type]，
 * 本件不写死；皮肤越界值由 [SkinSpec.sanitized] 先行夹取，这里再兜底一次。
 */
fun typeFor(kind: TypeKind, spec: SkinSpec): TypeMetrics {
    val scale = spec.type.scale.coerceIn(SCALE_MIN, SCALE_MAX)
    val lineHeight = spec.type.lineHeight.coerceAtLeast(1f)
    val letterSpacing = spec.type.letterSpacing.coerceIn(-0.1f, 0.3f)
    return TypeMetrics(
        fontSizeSp = (baseFontSp.getValue(kind) * scale),
        lineHeightMultiplier = lineHeight,
        letterSpacingEm = letterSpacing,
        paragraphIndentEm = indentEm.getValue(kind),
        marginHorizontalDp = marginDp.getValue(kind),
    )
}
