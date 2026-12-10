package io.legado.app.ui.book.read.ink

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import io.legado.app.help.HighlightStyle
import io.legado.app.help.HighlightStyle.Deco
import io.legado.app.help.HighlightStyle.FillShape
import io.legado.app.help.HighlightStyle.Kind
import io.legado.app.help.HighlightStyle.Underline
import androidx.compose.ui.graphics.luminance
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * 高亮装饰线绘制通道（W6-A）：在 [DrawScope] 上按 [HighlightStyle] 画**一行**的高亮装饰。
 *
 * 调用口径（与 `InkSelectionSource.lineRectsOf` 对齐）：
 *  - [rect] = 单行字框并集（横排一行 / 竖排一列各调一次），**不要**把整段揉成一个大框；
 *  - 底色按 `style.fillShape` 分支；下划线 / 删除线 / 框 / 着重号按各自非空字段叠加；
 *  - 本件纯 Compose UI 绘制，不持有页面、不落库、不改既有样式。
 *
 * 颜色兜底：装饰字段颜色为 `0`（ARGB 全零，alpha 0、RGB 全 0）时，取 [fill] 同色加深（RGB ×0.7，alpha 不变）；
 * 字段为 `null` 时对应通道整路关闭。判定口径见《规格.md》§3。
 */
fun DrawScope.drawBandDecor(rect: Rect, style: HighlightStyle, fill: Color) {
    if (rect.width <= 0f || rect.height <= 0f) return
    drawBandFill(rect, style.resolvedFillShape, fill)
    style.underline?.let { drawUnderline(rect, it, fill) }
    style.strike?.let { drawStrike(rect, it, fill) }
    style.box?.let { drawBox(rect, it, fill) }
    style.emphasis?.let { drawEmphasis(rect, it, fill) }
}

// ───────────────────────────── 底色 ─────────────────────────────

/** 按 [FillShape] 画行底色；[fill] 透明时整路不落笔。 */
private fun DrawScope.drawBandFill(rect: Rect, shape: FillShape, fill: Color) {
    if (fill == Color.Transparent) return
    when (shape) {
        FillShape.RECTANGLE -> drawRect(color = fill, topLeft = rect.topLeft, size = rect.size)

        FillShape.ROUNDED -> drawRoundRect(
            color = fill,
            topLeft = rect.topLeft,
            size = rect.size,
            cornerRadius = CornerRadius(rect.size.minDimension * ROUNDED_RADIUS_RATIO),
        )

        FillShape.PILL -> drawRoundRect(
            color = fill,
            topLeft = rect.topLeft,
            size = rect.size,
            cornerRadius = CornerRadius(rect.size.minDimension * PILL_RADIUS_RATIO),
        )

        // 荧光笔：基线 View 层为异形圆角 + 横向渐变；本通道无渐变 / 逐角半径数据，退化为整行矩形。
        FillShape.MARKER -> drawRect(color = fill, topLeft = rect.topLeft, size = rect.size)

        // 半底：横排填下半；竖排填右半（竖排一列的阅读走向自上而下，右半为起笔侧）。
        FillShape.HALF -> {
            val half = if (rect.isVertical) {
                Rect(rect.center.x, rect.top, rect.right, rect.bottom)
            } else {
                Rect(rect.left, rect.center.y, rect.right, rect.bottom)
            }
            drawRect(color = fill, topLeft = half.topLeft, size = half.size)
        }

        // 贴基线条：横排贴底边一条；竖排贴左边一条（竖排基线对应列的左缘）。
        FillShape.BASELINE -> {
            val strip = if (rect.isVertical) {
                Rect(rect.left, rect.top, rect.left + rect.width * BASELINE_STRIP_RATIO, rect.bottom)
            } else {
                Rect(rect.left, rect.bottom - rect.height * BASELINE_STRIP_RATIO, rect.right, rect.bottom)
            }
            drawRect(color = fill, topLeft = strip.topLeft, size = strip.size)
        }
    }
}

// ───────────────────────────── 下划线 ─────────────────────────────

/**
 * 下划线：横排贴底、竖排贴左；线型按 [Underline.kind] 分支。
 * 线宽取 [UNDERLINE_STROKE_PX] px 常量（≈1.5dp @ 基线密度；未消费 `underline.width`，口径见规格.md §2）。
 */
private fun DrawScope.drawUnderline(rect: Rect, underline: Underline, fallback: Color) {
    val color = if (underline.color != 0) Color(underline.color) else fallback.contrastSafe()
    val stroke = UNDERLINE_STROKE_PX
    if (rect.isVertical) {
        when (underline.kind) {
            Kind.SOLID -> drawLine(
                color, Offset(rect.left + stroke / 2f, rect.top),
                Offset(rect.left + stroke / 2f, rect.bottom), stroke,
            )
            Kind.DOUBLE -> {
                val separation = stroke + DOUBLE_SEPARATION_PX
                drawLine(
                    color, Offset(rect.left + separation / 2f, rect.top),
                    Offset(rect.left + separation / 2f, rect.bottom), stroke,
                )
                drawLine(
                    color, Offset(rect.right - separation / 2f, rect.top),
                    Offset(rect.right - separation / 2f, rect.bottom), stroke,
                )
            }
            Kind.DASHED -> dashedVertical(rect, color, stroke)
            Kind.DOTTED -> dottedVertical(rect, color, stroke)
            Kind.WAVY -> waveVertical(rect, color, stroke)
        }
    } else {
        val y = rect.bottom - stroke / 2f
        when (underline.kind) {
            Kind.SOLID -> drawLine(color, Offset(rect.left, y), Offset(rect.right, y), stroke)
            Kind.DOUBLE -> {
                val separation = stroke + DOUBLE_SEPARATION_PX
                drawLine(
                    color, Offset(rect.left, rect.bottom - separation / 2f),
                    Offset(rect.right, rect.bottom - separation / 2f), stroke,
                )
                drawLine(
                    color, Offset(rect.left, rect.bottom + separation / 2f),
                    Offset(rect.right, rect.bottom + separation / 2f), stroke,
                )
            }
            Kind.DASHED -> dashedHorizontal(rect, y, color, stroke)
            Kind.DOTTED -> dottedHorizontal(rect, y, color, stroke)
            Kind.WAVY -> waveHorizontal(rect, color, stroke)
        }
    }
}

private fun DrawScope.dashedHorizontal(rect: Rect, y: Float, color: Color, stroke: Float) {
    var x = rect.left
    while (x < rect.right) {
        val end = min(x + DASH_LENGTH_PX, rect.right)
        drawLine(color, Offset(x, y), Offset(end, y), stroke)
        x += DASH_LENGTH_PX + DASH_GAP_PX
    }
}

private fun DrawScope.dashedVertical(rect: Rect, color: Color, stroke: Float) {
    val x = rect.left + stroke / 2f
    var y = rect.top
    while (y < rect.bottom) {
        val end = min(y + DASH_LENGTH_PX, rect.bottom)
        drawLine(color, Offset(x, y), Offset(x, end), stroke)
        y += DASH_LENGTH_PX + DASH_GAP_PX
    }
}

private fun DrawScope.dottedHorizontal(rect: Rect, y: Float, color: Color, stroke: Float) {
    val radius = stroke / 2f
    var center = rect.left + radius
    while (center <= rect.right) {
        drawCircle(color, radius, Offset(center, y))
        center += DOT_STEP_PX
    }
}

private fun DrawScope.dottedVertical(rect: Rect, color: Color, stroke: Float) {
    val radius = stroke / 2f
    val x = rect.left + radius
    var center = rect.top + radius
    while (center <= rect.bottom) {
        drawCircle(color, radius, Offset(x, center))
        center += DOT_STEP_PX
    }
}

private fun DrawScope.waveHorizontal(rect: Rect, color: Color, stroke: Float) {
    val path = Path()
    val amplitude = stroke * WAVE_AMPLITUDE_RATIO
    var x = rect.left
    path.moveTo(x, waveAxis(rect.left, x, rect.bottom, amplitude))
    while (x < rect.right) {
        x = min(x + WAVE_STEP_PX, rect.right)
        path.lineTo(x, waveAxis(rect.left, x, rect.bottom, amplitude))
    }
    drawPath(path, color, style = Stroke(stroke))
}

private fun DrawScope.waveVertical(rect: Rect, color: Color, stroke: Float) {
    val path = Path()
    val amplitude = stroke * WAVE_AMPLITUDE_RATIO
    var y = rect.top
    path.moveTo(waveAxis(rect.top, y, rect.left, amplitude), y)
    while (y < rect.bottom) {
        y = min(y + WAVE_STEP_PX, rect.bottom)
        path.lineTo(waveAxis(rect.top, y, rect.left, amplitude), y)
    }
    drawPath(path, color, style = Stroke(stroke))
}

/** 波浪轴偏移：基准边 [base] 上下正弦摆动；[origin] 为线段起点（横排 x0 / 竖排 y0）。 */
private fun waveAxis(origin: Float, along: Float, base: Float, amplitude: Float): Float =
    base + amplitude * sin((along - origin) / WAVE_LENGTH_PX * 2.0 * PI).toFloat()

// ───────────────────────────── 删除线 ─────────────────────────────

/** 删除线：横排走水平中线；竖排走竖直中线。 */
private fun DrawScope.drawStrike(rect: Rect, deco: Deco, fallback: Color) {
    val color = decoColor(deco, fallback)
    val stroke = STRIKE_STROKE_PX
    if (rect.isVertical) {
        drawLine(
            color, Offset(rect.center.x, rect.top),
            Offset(rect.center.x, rect.bottom), stroke,
        )
    } else {
        drawLine(
            color, Offset(rect.left, rect.center.y),
            Offset(rect.right, rect.center.y), stroke,
        )
    }
}

// ───────────────────────────── 框 ─────────────────────────────

/** 描边框：Stroke 口径，内缩半线宽避免描边压出字框外缘。 */
private fun DrawScope.drawBox(rect: Rect, deco: Deco, fallback: Color) {
    val color = decoColor(deco, fallback)
    val stroke = BOX_STROKE_PX
    val inset = stroke / 2f
    val inner = Rect(
        rect.left + inset, rect.top + inset,
        rect.right - inset, rect.bottom - inset,
    )
    if (inner.right > inner.left && inner.bottom > inner.top) {
        drawRect(color = color, topLeft = inner.topLeft, size = inner.size, style = Stroke(stroke))
    }
}

// ───────────────────────────── 着重号 ─────────────────────────────

/**
 * 着重号：横排沿底边外侧排点，竖排沿右边外侧排点；点间距 = 行高 / 3。
 * 横排行高 = rect.height；竖排行高 = rect.width（列宽）。
 */
private fun DrawScope.drawEmphasis(rect: Rect, deco: Deco, fallback: Color) {
    val color = decoColor(deco, fallback)
    val dotRadius = rect.size.minDimension * EMPHASIS_RADIUS_RATIO
    if (rect.isVertical) {
        val centerX = rect.right + dotRadius
        val step = rect.width / EMPHASIS_DOT_SPACING_DIVISOR
        var y = rect.top + dotRadius
        while (y <= rect.bottom) {
            drawCircle(color, dotRadius, Offset(centerX, y))
            y += step
        }
    } else {
        val centerY = rect.bottom - dotRadius
        val step = rect.height / EMPHASIS_DOT_SPACING_DIVISOR
        var x = rect.left + dotRadius
        while (x <= rect.right) {
            drawCircle(color, dotRadius, Offset(x, centerY))
            x += step
        }
    }
}

// ───────────────────────────── 颜色兜底 ─────────────────────────────

/** Deco 取色：`color != 0` 用自身色；`color == 0` 回退 [fallback] 加深；`deco == null` 由调用方短路。 */
private fun decoColor(deco: Deco?, fallback: Color): Color {
    val raw = deco?.color ?: return fallback
    return if (raw != 0) Color(raw) else fallback.contrastSafe()
}

/**
 * 兜底取色（样式没给线色时用底色派生）：
 * 亮底才加深（加深后比底色暗，看得见）；暗底/夜读原样用——暗底上再压暗只会更糊。
 * 判据用相对亮度 [DARKEN_MIN_LUMINANCE]（0.3 附近把「浅色填充」和「夜态压暗后的带色」分开）。
 */
private fun Color.contrastSafe(): Color {
    val l = luminance()
    if (l <= DARKEN_MIN_LUMINANCE) return this
    // 极浅填充（如烛光/纸面黄）单独再压深一档：只压 0.7 时线/底只有 1.37~1.44，
    // 贴着 1.4 的线过不去；这类填充不常见，压到 0.6 观感仍是同色深一档。
    val ratio = if (l > PALE_FILL_LUMINANCE) PALE_DARKEN_RATIO else DARKEN_RATIO
    return copy(red = red * ratio, green = green * ratio, blue = blue * ratio)
}

/** 同色加深：RGB ×[DARKEN_RATIO]，alpha 保持不变。 */
private fun Color.darken(): Color = copy(
    red = red * DARKEN_RATIO,
    green = green * DARKEN_RATIO,
    blue = blue * DARKEN_RATIO,
)

/** 竖排判定：一列字框并集为高瘦矩形（height > width）；横排为宽扁矩形。 */
private val Rect.isVertical: Boolean get() = height > width

// ───────────────────────────── 像素常量 ─────────────────────────────

/** ROUNDED 圆角半径 = 短边 ×0.25。 */
private const val ROUNDED_RADIUS_RATIO: Float = 0.25f

/** PILL 圆角半径 = 短边 ×0.5（两端半圆）。 */
private const val PILL_RADIUS_RATIO: Float = 0.5f

/** BASELINE 贴边条厚度 = 短边 ×0.25。 */
private const val BASELINE_STRIP_RATIO: Float = 0.25f

/** 下划线线宽（px）：≈1.5dp @ 基线密度的近似常量；基线 View 默认 1.5dp。 */
private const val UNDERLINE_STROKE_PX: Float = 2f

/** 删除线线宽（px）。 */
private const val STRIKE_STROKE_PX: Float = 2f

/** 框线宽（px）。 */
private const val BOX_STROKE_PX: Float = 2f

/** 双下线两线间距 = 线宽 + 此常量（px）。 */
private const val DOUBLE_SEPARATION_PX: Float = 1f

/** 虚线：单段长度（px）。 */
private const val DASH_LENGTH_PX: Float = 6f

/** 虚线：段间空档（px）。 */
private const val DASH_GAP_PX: Float = 4f

/** 点线：圆点步进（px）。 */
private const val DOT_STEP_PX: Float = 3.5f

/** 波浪振幅 = 线宽 × 此系数。 */
private const val WAVE_AMPLITUDE_RATIO: Float = 1.5f

/** 波浪波长（px）。 */
private const val WAVE_LENGTH_PX: Float = 6f

/** 波浪折线步进（px）。 */
private const val WAVE_STEP_PX: Float = 2f

/** 着重号半径 = 短边 × 此系数。 */
private const val EMPHASIS_RADIUS_RATIO: Float = 0.08f

/** 着重号间距除数：行高 / 此值 = 点距。 */
private const val EMPHASIS_DOT_SPACING_DIVISOR: Float = 3f

/** 兜底加深系数（RGB 倍率）。 */
private const val DARKEN_RATIO: Float = 0.7f

/** 兜底加深的亮度门槛：高于此值视为「亮底填充」，加深才有对比收益。 */
private const val DARKEN_MIN_LUMINANCE: Float = 0.3f

/** 极浅填充的亮度门槛（黄系）：超过它按 [PALE_DARKEN_RATIO] 再压深一档。 */
private const val PALE_FILL_LUMINANCE: Float = 0.7f

/** 极浅填充的加深比（0.6：线/底 1.37→1.50，观感仍同色）。 */
private const val PALE_DARKEN_RATIO: Float = 0.6f
