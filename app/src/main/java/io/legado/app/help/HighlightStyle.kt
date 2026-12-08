package io.legado.app.help

/**
 * 可组合的正文高亮样式。颜色值为 ARGB，0 或 null 表示对应通道关闭。
 */
data class HighlightStyle(
    val fill: Int = 0,
    val fillShape: FillShape? = null,
    val textColor: Int = 0,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Underline? = null,
    val strike: Deco? = null,
    val box: Deco? = null,
    val emphasis: Deco? = null,
    val shadow: Shadow? = null,
    val fontPath: String = "",
    val pillPaddingScale: Float? = null,
    val fontSize: Float? = null,
    val letterSpacing: Float? = null,
    // Requested ink-to-edge distance in dp; null keeps the legacy shape and layout.
    val horizontalPadding: Float? = null,
    // Keep the optional padding out of text layout unless explicitly requested.
    val reserveTextSpace: Boolean = false
) {
    data class Underline(
        val kind: Kind = Kind.SOLID,
        val color: Int = 0,
        val width: Float = DEFAULT_WIDTH,
        val distance: Float = DEFAULT_DISTANCE
    ) {
        fun normalized(): Underline {
            @Suppress("USELESS_ELVIS")
            val normalizedKind = kind ?: Kind.SOLID
            val normalizedWidth = width.takeIf { it.isFinite() }
                ?.coerceIn(MIN_WIDTH, MAX_WIDTH)
                ?: DEFAULT_WIDTH
            val normalizedDistance = distance.takeIf { it.isFinite() }
                ?.coerceIn(MIN_DISTANCE, MAX_DISTANCE)
                ?: DEFAULT_DISTANCE
            return if (
                normalizedKind == kind &&
                normalizedWidth == width &&
                normalizedDistance == distance
            ) {
                this
            } else {
                copy(
                    kind = normalizedKind,
                    width = normalizedWidth,
                    distance = normalizedDistance
                )
            }
        }

        companion object {
            const val DEFAULT_WIDTH = 1f
            const val MIN_WIDTH = 0f
            const val MAX_WIDTH = 10f
            const val DEFAULT_DISTANCE = 0f
            const val MIN_DISTANCE = 0f
            const val MAX_DISTANCE = 30f
        }
    }

    data class Deco(val color: Int = 0)

    data class Shadow(
        val radius: Float = 3f,
        val dx: Float = 2f,
        val dy: Float = 2f,
        val color: Int = 0x80000000.toInt()
    ) {
        fun normalized(): Shadow {
            val normalizedRadius = radius.takeIf { it.isFinite() }?.coerceIn(0f, 10f) ?: 0f
            val normalizedDx = dx.takeIf { it.isFinite() }?.coerceIn(-10f, 10f) ?: 0f
            val normalizedDy = dy.takeIf { it.isFinite() }?.coerceIn(-10f, 10f) ?: 0f
            return if (
                normalizedRadius == radius && normalizedDx == dx && normalizedDy == dy
            ) {
                this
            } else {
                copy(radius = normalizedRadius, dx = normalizedDx, dy = normalizedDy)
            }
        }
    }

    enum class Kind { SOLID, WAVY, DASHED, DOTTED, DOUBLE }

    enum class FillShape { RECTANGLE, ROUNDED, MARKER, HALF, BASELINE, PILL }

    /** 填充形状未指定时默认矩形；避免空形状落到无背景绘制分支。 */
    val resolvedFillShape: FillShape
        get() = fillShape ?: FillShape.RECTANGLE

    /** 字体路径归一为空串；避免 `""` 与缺省混判成两条不同通道。 */
    val resolvedFontPath: String
        get() = fontPath.orEmpty()

    /** 胶囊内边距比例夹回 0.25~2，NaN/无穷回退 1；坏值不进绘制。 */
    val resolvedPillPaddingScale: Float
        get() = pillPaddingScale?.takeIf { it.isFinite() }?.coerceIn(0.25f, 2f) ?: 1f

    /** 字号夹回 5~100，非法有限值回 null；超出排版合理范围的字号不生效。 */
    val resolvedFontSize: Float?
        get() = fontSize?.takeIf { it.isFinite() }?.coerceIn(5f, 100f)

    /** 字距夹回 -0.5~1，非法有限值回 null；避免字距把字挤成一团或散架。 */
    val resolvedLetterSpacing: Float?
        get() = letterSpacing?.takeIf { it.isFinite() }?.coerceIn(-0.5f, 1f)

    /** 水平内边距夹回 0~64，非法有限值回 null；边距过大不会撑破行宽。 */
    val resolvedHorizontalPadding: Float?
        get() = horizontalPadding?.takeIf { it.isFinite() }?.coerceIn(0f, 64f)

    // Text-only overlays must not introduce new background caps or padding boundaries.
    /** 背景几何是否一致：纯文字叠加不引入新背景帽/边界，据此判断背景能否复用同一绘制路径。 */
    fun hasSameFillGeometry(other: HighlightStyle): Boolean =
        fill == other.fill && resolvedFillShape == other.resolvedFillShape &&
            resolvedHorizontalPadding == other.resolvedHorizontalPadding &&
            (resolvedFillShape != FillShape.PILL || resolvedPillPaddingScale == other.resolvedPillPaddingScale)

    /** 是否改动排版度量：字号/字距变化会改行宽与折行，供上层决定是否重排。 */
    val changesTextMetrics: Boolean
        get() = resolvedFontSize != null || resolvedLetterSpacing != null

    /** 是否空样式：全通道关闭即无绘制内容，可走快速路径跳过渲染。 */
    val isEmpty: Boolean
        get() = fill == 0 && textColor == 0 && !bold && !italic &&
            underline == null && strike == null && box == null && emphasis == null &&
            shadow == null && resolvedFontPath.isEmpty() && !changesTextMetrics && resolvedHorizontalPadding == null

    /** 是否需逐列绘制：文字类叠加逐列落色，纯填色可走整段快速路径。 */
    val needsPerColumnDraw: Boolean
        get() = textColor != 0 || bold || italic || underline != null || strike != null ||
            box != null || emphasis != null || shadow != null || resolvedFontPath.isNotEmpty() || changesTextMetrics ||
            resolvedHorizontalPadding != null

    /** 绘制前归一：非法/越界值夹回合法区间，合法实例直接复用不新建对象。 */
    fun normalized(): HighlightStyle {
        val normalizedUnderline = underline?.normalized()
        val normalizedShadow = shadow?.normalized()
        val normalizedPadding = pillPaddingScale?.let { resolvedPillPaddingScale }
        return if (normalizedUnderline === underline && normalizedShadow === shadow &&
            normalizedPadding == pillPaddingScale && resolvedFontSize == fontSize &&
            resolvedLetterSpacing == letterSpacing && resolvedHorizontalPadding == horizontalPadding
        ) {
            this
        } else {
            copy(underline = normalizedUnderline, shadow = normalizedShadow,
                pillPaddingScale = normalizedPadding, fontSize = resolvedFontSize,
                letterSpacing = resolvedLetterSpacing, horizontalPadding = resolvedHorizontalPadding)
        }
    }

    companion object {
        /**
         * 按通道 last-wins 合并；空样式不覆盖已配置通道，布尔叠加为或。
         * 为什么逐通道合并：多层高亮叠加时只补各自开启的通道，避免一层空样式把另一层配置抹掉。
         */
        fun merge(base: HighlightStyle?, other: HighlightStyle): HighlightStyle {
            val current = base ?: HighlightStyle()
            return current.copy(
                fill = if (other.fill != 0) other.fill else current.fill,
                fillShape = if (other.fill != 0) other.fillShape else current.fillShape,
                pillPaddingScale = if (other.fill != 0) other.pillPaddingScale else current.pillPaddingScale,
                textColor = if (other.textColor != 0) other.textColor else current.textColor,
                bold = other.bold || current.bold,
                italic = other.italic || current.italic,
                underline = other.underline ?: current.underline,
                strike = other.strike ?: current.strike,
                box = other.box ?: current.box,
                emphasis = other.emphasis ?: current.emphasis,
                shadow = other.shadow ?: current.shadow,
                fontPath = other.resolvedFontPath.ifEmpty { current.resolvedFontPath },
                fontSize = other.resolvedFontSize ?: current.resolvedFontSize,
                letterSpacing = other.resolvedLetterSpacing ?: current.resolvedLetterSpacing,
                horizontalPadding = other.resolvedHorizontalPadding ?: current.resolvedHorizontalPadding,
                reserveTextSpace = if (other.resolvedHorizontalPadding != null) {
                    other.reserveTextSpace
                } else {
                    current.reserveTextSpace
                }
            )
        }
    }
}
