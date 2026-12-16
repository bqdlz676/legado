package io.legado.app.contrast.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.contrast.design.Tokens
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * 启动动画（原文-02，逐字对齐时间线，固定 2800ms，无跳过、无进度条、无 Logo 闪屏）：
 * 0–400 墨滴坠落 → 400–700 炸裂 46 粒 → 700–1000 回聚成竖排「落文」→ 1000–1200 金粉爆 72 粒 →
 * 1200–1600 远山浮现 → 1400–1800 暖金线扫过收束为金点 → 1800 标语 → 2200–2800 淡出。
 * 粒子上限 46 + 72 = 118（原文-02 性能：≤140 粒）；全程序化绘制，不带位图。
 * 用 withFrameNanos 逐帧读到 elapsed 后只改 draw 阶段读取的状态，不停留在 composition 重建。
 */
private data class InkBit(val angle: Float, val dist: Float, val radius: Float, val kind: Int, val warm: Boolean)
private data class GoldBit(val angle: Float, val dist: Float, val radius: Float, val rise: Float, val sway: Float)

private val INK_BITS: List<InkBit> = Random(20261216).let { r ->
    List(46) { i ->
        InkBit(
            angle = r.nextFloat() * (PI.toFloat() * 2f),
            dist = 0.25f + r.nextFloat() * 0.75f,
            radius = (if (i % 5 == 0) 2.2f else 0.8f) + r.nextFloat() * 3.2f,
            kind = i % 3,
            warm = r.nextFloat() < 0.42f,
        )
    }
}

private val GOLD_BITS: List<GoldBit> = Random(720).let { r ->
    List(72) {
        GoldBit(
            angle = r.nextFloat() * (PI.toFloat() * 2f),
            dist = 0.12f + r.nextFloat() * 0.88f,
            radius = 0.7f + r.nextFloat() * 1.8f,
            rise = r.nextFloat(),
            sway = r.nextFloat() * 6.28f,
        )
    }
}

/** 远山脊线（相对高度，6 段 7 点；只勾轮廓不填色，原文-02）。 */
private val RIDGE = floatArrayOf(0.46f, 0.86f, 0.62f, 0.96f, 0.70f, 0.84f, 0.54f)

@Composable
fun SplashScreen(onDone: () -> Unit) {
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        var start = -1L
        while (true) {
            withFrameNanos { frame ->
                if (start < 0) start = frame
                elapsed = ((frame - start) / 1_000_000L).coerceAtMost(Tokens.DUR_SPLASH.toLong())
            }
            if (elapsed >= Tokens.DUR_SPLASH) break
        }
        onDone()
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Tokens.SplashBg),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawSplash(elapsed.toFloat())
        }
    }
}

private fun easeOutCubic(p: Float): Float = 1f - (1f - p.coerceIn(0f, 1f)).pow(3)

private fun DrawScope.drawSplash(ms: Float) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h * 0.40f
    val px = 1.dp.toPx()
    val fade = if (ms > 2200f) (1f - (ms - 2200f) / Tokens.DUR_SPLASH_FADE.toFloat()).coerceIn(0f, 1f) else 1f
    // 山最先消失（原文-02：淡出时山最先，字最后）。
    val mountainFade = if (ms > 2200f) (1f - (ms - 2200f) / 260f).coerceIn(0f, 1f) else 1f
    // 暖金线扫过时字面轮廓发光（峰值 1600ms）。
    val glowEnv = (1f - abs((ms - 1600f) / 220f)).coerceIn(0f, 1f)

    // 0ms 黑底 + 极淡的暖光呼吸（不让纯黑死板）。
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Tokens.BrandGold.copy(alpha = 0.05f * fade), Color.Transparent),
            center = Offset(cx, cy),
            radius = w * 0.56f,
        ),
        radius = w * 0.56f,
        center = Offset(cx, cy),
    )

    val charSize = 46.sp.toPx()
    val topBaseline = cy - charSize * 0.25f
    val bottomBaseline = cy + charSize * 1.02f

    // ---------- 0–400ms 墨滴坠落 ----------
    if (ms < 400f) {
        val p = (ms / 400f).coerceIn(0f, 1f)
        val drop = p.pow(2.1f)
        val r = 7f * px
        val y0 = -r * 5f
        val y = y0 + (cy - y0) * drop
        val dropPath = Path().apply {
            moveTo(cx, y - r * 3.2f)
            quadraticBezierTo(cx - r * 1.5f, y - r * 1.2f, cx - r * 0.9f, y)
            quadraticBezierTo(cx, y + r, cx + r * 0.9f, y)
            quadraticBezierTo(cx + r * 1.5f, y - r * 1.2f, cx, y - r * 3.2f)
            close()
        }
        drawPath(dropPath, Tokens.SplashInk.copy(alpha = 0.9f))
        drawCircle(Tokens.BrandGold.copy(alpha = 0.55f), r * 0.34f, Offset(cx - r * 0.25f, y - r * 0.28f))
    }

    // ---------- 400–700 炸裂，700–1000 回聚 ----------
    if (ms >= 400f && ms < 1000f) {
        val burst = ((ms - 400f) / 300f).coerceIn(0f, 1f)
        val converge = ((ms - 700f) / 300f).coerceIn(0f, 1f)
        val maxR = 60f * px
        val vanish = if (converge > 0.7f) ((1f - converge) / 0.3f).coerceIn(0f, 1f) else 1f
        for (b in INK_BITS) {
            val dx = cos(b.angle)
            val dy = sin(b.angle)
            val rIn = maxR * b.dist * easeOutCubic(burst) * (1f - converge * converge)
            val x = cx + dx * rIn
            val y = cy + dy * rIn
            val col = (if (b.warm) Tokens.BrandGold else Tokens.SplashInk).copy(alpha = 0.86f * vanish)
            val rr = b.radius * px
            when (b.kind) {
                0 -> drawCircle(col, rr, Offset(x, y))
                1 -> drawLine(
                    col,
                    Offset(x, y),
                    Offset(x + dx * rr * 4.2f, y + dy * rr * 4.2f),
                    strokeWidth = 1.2f * px,
                    cap = StrokeCap.Round,
                )
                else -> drawCircle(col, rr * 1.5f, Offset(x, y))
            }
        }
    }

    // ---------- 700–1000 竖排「落文」从墨迹里渗出来 ----------
    val charIn = ((ms - 680f) / 320f).coerceIn(0f, 1f)
    if (charIn > 0f) {
        val a = easeOutCubic(charIn) * fade
        // 水渍底：先淡得像水渍，再凝成浓墨。
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Tokens.SplashInk.copy(alpha = 0.09f * a), Color.Transparent),
                center = Offset(cx, cy + charSize * 0.4f),
                radius = charSize * 2.0f,
            ),
            radius = charSize * 2.0f,
            center = Offset(cx, cy + charSize * 0.4f),
        )
        val grow = 1.16f - 0.16f * easeOutCubic(charIn)
        drawIntoCanvas { canvas ->
            val inkPaint = Paint().apply {
                isAntiAlias = true
                color = Tokens.SplashInk.copy(alpha = 0.96f * a).toArgb()
                typeface = Typeface.SERIF
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }
            // 扫线时的金色轮廓辉光：外扩 8 向低透明描两遍，代替不可控的 BlurMaskFilter。
            if (glowEnv > 0f) {
                val glowPaint = Paint(inkPaint).apply {
                    color = Tokens.BrandGold.copy(alpha = 0.16f * a * glowEnv).toArgb()
                }
                glowPaint.textSize = charSize * grow * 1.035f
                val off = 2.2f * px
                for (k in 0 until 8) {
                    val ang = k * (PI.toFloat() / 4f)
                    canvas.nativeCanvas.drawText("落", cx + cos(ang) * off, topBaseline + sin(ang) * off, glowPaint)
                    canvas.nativeCanvas.drawText("文", cx + cos(ang) * off, bottomBaseline + sin(ang) * off, glowPaint)
                }
            }
            inkPaint.textSize = charSize * grow
            canvas.nativeCanvas.drawText("落", cx, topBaseline, inkPaint)
            canvas.nativeCanvas.drawText("文", cx, bottomBaseline, inkPaint)
        }
    }

    // ---------- 1000–1200 金粉爆，飘 0.5s 亮度衰减到 0 ----------
    if (ms >= 1000f && ms < 1650f) {
        val p = ((ms - 1000f) / 650f).coerceIn(0f, 1f)
        val out = easeOutCubic((p / 0.36f).coerceIn(0f, 1f))
        val a = (1f - p).coerceIn(0f, 1f) * fade
        for (g in GOLD_BITS) {
            val dist = w * 0.34f * g.dist * out
            val gx = cx + cos(g.angle) * dist
            val gy = cy + sin(g.angle) * dist * 0.82f - g.rise * 26f * px * p + sin(p * 6.28f + g.sway) * 4f * px * p
            drawCircle(Tokens.BrandGold.copy(alpha = 0.85f * a), g.radius * px, Offset(gx, gy))
            drawCircle(Tokens.BgPage.copy(alpha = 0.5f * a), g.radius * 0.38f * px, Offset(gx, gy))
        }
    }

    // ---------- 1200–1600 远山浮现（只勾轮廓；山腰雾气缓慢左右飘动） ----------
    val mountainIn = ((ms - 1200f) / 400f).coerceIn(0f, 1f)
    if (mountainIn > 0f) {
        val ma = easeOutCubic(mountainIn) * 0.25f * mountainFade
        val baseY = h * 0.80f
        val peakH = h * 0.095f
        val xStep = w / (RIDGE.size - 1)
        val ridge = Path().apply {
            moveTo(0f, baseY - peakH * RIDGE[0])
            for (i in 1 until RIDGE.size) {
                val ex = i * xStep
                val ey = baseY - peakH * RIDGE[i]
                quadraticBezierTo(ex - xStep * 0.55f, ey - peakH * 0.10f, ex, ey)
            }
        }
        drawPath(ridge, Tokens.SplashInk.copy(alpha = ma), style = Stroke(width = 1.2f * px, cap = StrokeCap.Round))
        // 远一层更淡的山影
        val farRidge = Path().apply {
            moveTo(0f, baseY + 6f * px)
            for (i in 1 until RIDGE.size) {
                val ex = i * xStep
                val ey = baseY + 6f * px - peakH * 0.62f * (1f - RIDGE[i]) * 1.6f
                quadraticBezierTo(ex - xStep * 0.5f, ey + peakH * 0.06f, ex, ey)
            }
        }
        drawPath(farRidge, Tokens.SplashInk.copy(alpha = ma * 0.55f), style = Stroke(width = 1f * px))
        val drift = sin(ms * 0.0012f) * w * 0.05f
        drawRect(
            brush = Brush.horizontalGradient(
                listOf(Color.Transparent, Tokens.MistWhite.copy(alpha = 0.5f * ma * 3f * mountainFade), Color.Transparent),
            ),
            topLeft = Offset(-w * 0.1f + drift, baseY - peakH * 0.46f),
            size = Size(w * 1.2f, 15f * px),
        )
    }

    // ---------- 1400–1800 暖金线扫过（有顿挫）→ 收束成金点 ----------
    val sweep = ((ms - 1400f) / 400f).coerceIn(0f, 1f)
    if (ms >= 1400f) {
        val lineY = h * 0.605f
        val x0 = w * 0.12f
        val x1 = w * 0.88f
        val eased = (sweep + 0.022f * sin(sweep * 21f) * (1f - sweep)).coerceIn(0f, 1f)
        val endX = x0 + (x1 - x0) * eased
        if (endX > x0 + 1f) {
            drawLine(
                brush = Brush.horizontalGradient(
                    listOf(Tokens.BrandGold.copy(alpha = 0f), Tokens.BrandGold.copy(alpha = 0.92f * fade), Tokens.BrandGold.copy(alpha = 0.92f * fade)),
                    startX = x0, endX = endX,
                ),
                start = Offset(x0, lineY),
                end = Offset(endX, lineY),
                strokeWidth = 1.5f * px,
                cap = StrokeCap.Round,
            )
        }
        if (sweep >= 1f) {
            drawCircle(Tokens.BrandGold.copy(alpha = 0.30f * fade), 8.5f * px, Offset(x1, lineY))
            drawCircle(Tokens.BrandGold.copy(alpha = 0.95f * fade), 2.6f * px, Offset(x1, lineY))
        }
    }

    // ---------- 1800ms 标语（12sp 云灰，不加粗不加斜，淡入 400ms） ----------
    val tagIn = ((ms - 1800f) / 400f).coerceIn(0f, 1f)
    if (tagIn > 0f) {
        drawIntoCanvas { canvas ->
            val p = Paint().apply {
                isAntiAlias = true
                color = Tokens.TextTertiary.copy(alpha = easeOutCubic(tagIn) * fade).toArgb()
                textSize = 12.sp.toPx()
                typeface = Typeface.SERIF
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.14f
            }
            canvas.nativeCanvas.drawText("读其文，知其人，通其时。", cx, h * 0.90f, p)
        }
    }
}