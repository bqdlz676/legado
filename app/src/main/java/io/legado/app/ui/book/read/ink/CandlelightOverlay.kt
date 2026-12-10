package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import io.legado.app.help.candlelight.CandlelightGradient
import kotlin.math.hypot

/**
 * 阅读页烛光渐变叠加层（渲染层，不碰排版 / 翻页 / 字体链）。
 *
 * 消费内核 [CandlelightGradient.Params]：恒等参数（`enabled = false`）不绘制任何东西；
 * 开启时按四角亮度与径向半径画左上 2800K 暖光径向渐变。本层只做背景绘制，不挂任何
 * `pointerInput`，不拦截点击 / 翻页手势，触摸事件透传给下层引擎 View 与手势遮罩。
 *
 * 色值一律取 [InkTokens] 冻结 token；强度 / 四角亮度的衰减口径在内核，本层不另造曲线。
 */
@Composable
fun CandlelightOverlay(
    params: CandlelightGradient.Params,
    modifier: Modifier = Modifier,
) {
    if (!params.enabled) return

    var size by remember { mutableStateOf(IntSize.Zero) }
    val brush = remember(params, size) {
        candlelightBrush(params, size.width, size.height)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .background(brush = brush),
    )
}

/**
 * 由内核参数装配径向渐变：圆心 = 归一化光源位置，半径 = 强度 × 基准半径 × 视图对角线；
 * 三段色停分别取光源角、两侧角均值、对角角的亮度做透明度调制。
 */
private fun candlelightBrush(
    params: CandlelightGradient.Params,
    widthPx: Int,
    heightPx: Int,
): Brush {
    val w = widthPx.toFloat().coerceAtLeast(1f)
    val h = heightPx.toFloat().coerceAtLeast(1f)
    val diagonal = hypot(w, h).coerceAtLeast(1f)
    val center = Offset(params.sourceX * w, params.sourceY * h)
    val radius = (params.radius * diagonal).coerceAtLeast(1f)

    val sideBrightness = (params.topRight + params.bottomLeft) / 2f
    val centerAlpha = InkTokens.CANDLELIGHT_ALPHA * params.intensity * params.topLeft
    val midAlpha = InkTokens.CANDLELIGHT_ALPHA * params.intensity * sideBrightness * 0.6f
    val edgeAlpha = InkTokens.CORNER_SHADE_ALPHA * params.intensity * (1f - params.bottomRight)

    return Brush.radialGradient(
        colorStops = arrayOf(
            0f to InkTokens.BRAND_GOLD.copy(alpha = centerAlpha.coerceIn(0f, 1f)),
            0.5f to InkTokens.BRAND_COPPER.copy(alpha = midAlpha.coerceIn(0f, 1f)),
            1f to InkTokens.TEXT_PRIMARY.copy(alpha = edgeAlpha.coerceIn(0f, 1f)),
        ),
        center = center,
        radius = radius,
    )
}
