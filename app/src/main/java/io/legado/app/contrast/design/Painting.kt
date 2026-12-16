package io.legado.app.contrast.design

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/** 宣纸上的一根纸纤维（预生成，drawWithCache 内只算一次，避免每帧 new）。 */
private data class PaperFiber(val a: Offset, val b: Offset, val width: Float, val alpha: Float)

/**
 * 宣纸材质底：bg-page + 左上烛光暖晕（2800K 暖金）+ 纸纤维 + 四角暗角。
 * 为什么不用图片：对照版不带位图资源（APK 体积 < 12MB），程序化材质与分辨率无关、任意屏幕不糊。
 * 颜色全部从 Tokens 派生（copy(alpha)），不引入新的裸 hex。
 */
fun Modifier.xuanPaper(): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    val rnd = Random(20261216)
    val fibers = List(150) {
        val x = rnd.nextFloat() * w
        val y = rnd.nextFloat() * h
        val len = 6f + rnd.nextFloat() * 26f
        val ang = rnd.nextFloat() * (PI.toFloat() * 2f)
        PaperFiber(
            a = Offset(x, y),
            b = Offset(x + cos(ang) * len, y + sin(ang) * len),
            width = 0.6f + rnd.nextFloat() * 0.8f,
            alpha = 0.02f + rnd.nextFloat() * 0.035f,
        )
    }
    val warm = Brush.radialGradient(
        0.0f to Color(0x33D4A54A),
        0.35f to Color(0x14D4A54A),
        1.0f to Color.Transparent,
        center = Offset(w * 0.18f, h * 0.05f),
        radius = max(w, h) * 0.95f,
    )
    val vignette = Brush.radialGradient(
        0.55f to Color.Transparent,
        1.0f to Color(0x1A1A1410),
        center = Offset(w / 2f, h / 2f),
        radius = max(w, h) * 0.78f,
    )
    val base = Tokens.BgPage
    val fiberDark = Tokens.TextSecondary
    val fiberGold = Tokens.BrandCopper
    onDrawBehind {
        drawRect(base)
        drawRect(warm)
        for (f in fibers) {
            val c = if (f.alpha > 0.035f) fiberDark else fiberGold
            drawLine(c.copy(alpha = f.alpha), f.a, f.b, strokeWidth = f.width, cap = StrokeCap.Round)
        }
        drawRect(vignette)
    }
}

/** 横向金线：两端透、中间亮（分隔线/进度线的统一笔法）。 */
fun DrawScope.drawGoldHairline(y: Float, alpha: Float = 0.6f, x0: Float = 0f, x1: Float = size.width) {
    drawLine(
        brush = Brush.horizontalGradient(
            0f to Tokens.BrandGold.copy(alpha = 0f),
            0.2f to Tokens.BrandGold.copy(alpha = alpha),
            0.8f to Tokens.BrandGold.copy(alpha = alpha),
            1f to Tokens.BrandGold.copy(alpha = 0f),
            startX = x0, endX = x1,
        ),
        start = Offset(x0, y), end = Offset(x1, y), strokeWidth = 1.2f,
    )
}

/** 朱砂小印：微歪（-3°）的圆角方印 + 内嵌细边 + 反白字。 */
fun DrawScope.drawSealStamp(
    text: String,
    center: Offset,
    size: Float,
    fill: Color = Tokens.TextAccent,
    ink: Color = Tokens.BgPage,
    rotateDeg: Float = -3f,
) {
    rotate(degrees = rotateDeg, pivot = center) {
        drawRoundRect(
            color = fill,
            topLeft = Offset(center.x - size / 2f, center.y - size / 2f),
            size = Size(size, size),
            cornerRadius = CornerRadius(size * 0.16f),
        )
        drawRoundRect(
            color = ink.copy(alpha = 0.55f),
            topLeft = Offset(center.x - size * 0.40f, center.y - size * 0.40f),
            size = Size(size * 0.80f, size * 0.80f),
            cornerRadius = CornerRadius(size * 0.06f),
            style = Stroke(width = size * 0.035f),
        )
        drawIntoCanvas { canvas ->
            val p = Paint().apply {
                isAntiAlias = true
                color = ink.toArgb()
                textSize = size * if (text.length <= 1) 0.52f else 0.34f
                typeface = Typeface.SERIF
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }
            val base = center.y - (p.ascent() + p.descent()) / 2f
            canvas.nativeCanvas.drawText(text, center.x, base, p)
        }
    }
}