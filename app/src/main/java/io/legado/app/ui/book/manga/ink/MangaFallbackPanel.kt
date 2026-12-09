package io.legado.app.ui.book.manga.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkIconButton
import io.legado.app.ui.book.read.ink.InkTokens

/**
 * 漫画阅读兜底画面（验收口径 3：章节为空 / 图片失败 / 无网络都必须有画面，禁止白屏）。
 *
 * 三种分支共用居中竖排：自绘墨金图标 → 标题 → 说明文案 → 可选重试键。
 * 图标全部 Canvas 矢量自绘，不引位图资源；颜色只取 [InkTokens]，不套 Material 组件。
 *
 * @param kind 兜底分支；[MangaFallbackKind.NONE] 时本组件不组合（由壳层判空）。
 * @param message 模型回传的补充原因；为空时用各分支自带引导文案。
 * @param retryable 是否展示重试键；不可重试（如章节本身为空）只给提示。
 */
@Composable
fun MangaFallbackPanel(
    kind: MangaFallbackKind,
    message: String,
    retryable: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (kind == MangaFallbackKind.NONE) return

    val (title, fallbackMsg) = when (kind) {
        MangaFallbackKind.EMPTY -> "此章暂无内容" to "画卷留白，换一章看看"
        MangaFallbackKind.ERROR -> "画卷未能展开" to "图片加载失败，可重试一次"
        MangaFallbackKind.OFFLINE -> "当前未联网" to "离线缓存已用尽，联网后再继续阅读"
        MangaFallbackKind.NONE -> "" to ""
    }
    val shownMessage = message.ifBlank { fallbackMsg }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(InkTokens.BG_PAGE),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(32.dp),
        ) {
            FallbackIcon(kind = kind)

            BasicText(
                text = title,
                style = TextStyle(
                    fontFamily = InkFonts.composeTitleFamily,
                    fontSize = 18.sp,
                    color = InkTokens.TEXT_PRIMARY,
                ),
            )

            BasicText(
                text = shownMessage,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 13.sp,
                    color = InkTokens.TEXT_SECONDARY,
                    textAlign = TextAlign.Center,
                ),
            )

            if (retryable) {
                InkIconButton(onClick = onRetry) {
                    Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                        BasicText(
                            text = "重新加载",
                            style = TextStyle(
                                fontFamily = InkFonts.composeFamily,
                                fontSize = 14.sp,
                                color = InkTokens.BRAND_COPPER,
                            ),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 分支自绘图标：48dp 矢量墨金图形。
 *  - EMPTY：卷轴留白——两条淡金横线 + 居中一点暖金；
 *  - ERROR：朱砂断环（顶部留 12° 断口，描边不闭合，对齐空态卡断环口径）；
 *  - OFFLINE：云灰断环 + 一枚暖金小点压在环下沿。
 */
@Composable
private fun FallbackIcon(kind: MangaFallbackKind) {
    // Dp→Px 需要密度接收器；Canvas 的 DrawScope 自带密度，此处用 LocalDensity 显式取。
    val density = LocalDensity.current
    val ringStroke = with(density) { Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round) }
    Canvas(modifier = Modifier.size(48.dp)) {
        when (kind) {
            MangaFallbackKind.EMPTY -> {
                val cy = size.height / 2f
                val lineW = size.width * 0.56f
                val left = (size.width - lineW) / 2f
                drawLine(
                    color = InkTokens.BRAND_GOLD,
                    start = Offset(left, cy - 8.dp.toPx()),
                    end = Offset(left + lineW, cy - 8.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = InkTokens.BRAND_GOLD,
                    start = Offset(left, cy + 8.dp.toPx()),
                    end = Offset(left + lineW, cy + 8.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawCircle(color = InkTokens.BRAND_COPPER, radius = 2.5.dp.toPx(), center = Offset(size.width / 2f, cy))
            }

            MangaFallbackKind.ERROR -> brokenRing(InkTokens.TEXT_ACCENT, ringStroke)

            MangaFallbackKind.OFFLINE -> {
                brokenRing(InkTokens.TEXT_TERTIARY, ringStroke)
                drawCircle(
                    color = InkTokens.BRAND_GOLD,
                    radius = 2.5.dp.toPx(),
                    center = Offset(size.width / 2f, size.height * 0.72f),
                )
            }

            MangaFallbackKind.NONE -> Unit
        }
    }
}

/**
 * 断环几何：从顶部偏右起笔，顺时针画 348°，留一处 12° 断口。
 * 环心取画布中心，半径取短边 38%；抽成扩展函数便于离线核对角度与口径。
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.brokenRing(
    color: Color,
    stroke: Stroke,
    gapDegrees: Float = 12f,
) {
    val radius = size.minDimension * 0.38f
    val center = Offset(size.width / 2f, size.height / 2f)
    val oval = Rect(
        center.x - radius, center.y - radius,
        center.x + radius, center.y + radius,
    )
    drawArc(
        color = color,
        startAngle = -90f + gapDegrees / 2f,
        sweepAngle = 360f - gapDegrees,
        useCenter = false,
        style = stroke,
        topLeft = oval.topLeft,
        size = oval.size,
    )
}
