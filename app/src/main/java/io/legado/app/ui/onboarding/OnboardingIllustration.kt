package io.legado.app.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import io.legado.app.help.onboarding.OnboardingFocus
import io.legado.app.ui2.skin.model.SkinPalette

/**
 * 首启速览的三步线稿插画（W8）。
 *
 * 为什么用 Canvas 而不是位图：三步分别对应书架 / 阅读 / 地图三个主位，线稿可完全跟随
 * 当前皮肤色板（墨阶 + 暖金 + 朱砂印），不引入固定色位图，也避免包体再增资源。
 * 插画只做装饰，不承载新语义；步骤标题与说明仍由宿主文本与读屏播报。
 */
@Composable
fun OnboardingIllustration(
    focus: OnboardingFocus,
    palette: SkinPalette,
    modifier: Modifier = Modifier,
) {
    val ink = Color(palette.ink2)
    val inkLight = Color(palette.ink4)
    val gold = Color(palette.gold1)
    val goldSoft = Color(palette.gold2)
    val accent = Color(palette.accent)
    val glow = Color(palette.glowWarm)

    Canvas(modifier.size(width = 236.dp, height = 164.dp)) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.50f
        val hair = 1.4.dp.toPx()
        val bold = 2.4.dp.toPx()

        // 暖金晕光 + 细金圆环：三步共用底纹，把画面从纸面上「托」起来。
        drawCircle(glow.copy(alpha = 0.26f), radius = w * 0.30f, center = Offset(cx, cy))
        drawCircle(goldSoft.copy(alpha = 0.75f), radius = w * 0.30f, center = Offset(cx, cy), style = Stroke(hair))

        when (focus) {
            OnboardingFocus.BOOKSHELF -> {
                // 双层书架 + 三册线装书：书脊竖线、题签与金色书根。
                val shelfY = h * 0.72f
                drawLine(ink, Offset(w * 0.24f, shelfY), Offset(w * 0.76f, shelfY), bold, StrokeCap.Round)
                drawLine(inkLight, Offset(w * 0.28f, shelfY + h * 0.07f), Offset(w * 0.72f, shelfY + h * 0.07f), hair, StrokeCap.Round)
                listOf(
                    BookSpec(0.32f, 0.10f, 0.36f),
                    BookSpec(0.45f, 0.09f, 0.29f),
                    BookSpec(0.57f, 0.11f, 0.40f),
                ).forEach { book ->
                    val left = w * book.left
                    val width = w * book.width
                    val top = h * book.top
                    val bottom = shelfY
                    drawRoundRect(
                        color = paperColor(palette),
                        topLeft = Offset(left, top),
                        size = Size(width, bottom - top),
                        cornerRadius = CornerRadius(3f, 3f),
                        style = Stroke(bold),
                    )
                    drawLine(ink, Offset(left + width * 0.22f, top), Offset(left + width * 0.22f, bottom), hair)
                    // 题签：书脊上端的小金条。
                    drawRoundRect(
                        color = gold.copy(alpha = 0.85f),
                        topLeft = Offset(left + width * 0.40f, top + (bottom - top) * 0.16f),
                        size = Size(width * 0.38f, (bottom - top) * 0.22f),
                        cornerRadius = CornerRadius(2f, 2f),
                    )
                    // 书根一点朱砂。
                    drawCircle(accent.copy(alpha = 0.85f), radius = width * 0.09f, center = Offset(left + width * 0.58f, bottom - (bottom - top) * 0.14f))
                }
            }

            OnboardingFocus.READER -> {
                // 摊开的书页：左右页弧线 + 竖排文字线 + 右上朱砂印。
                val pageTop = h * 0.30f
                val pageBottom = h * 0.72f
                val spineX = cx
                val leftPage = Path().apply {
                    moveTo(spineX, pageTop + h * 0.03f)
                    quadraticTo(w * 0.36f, pageTop - h * 0.03f, w * 0.25f, pageTop + h * 0.02f)
                    lineTo(w * 0.27f, pageBottom - h * 0.02f)
                    quadraticTo(w * 0.38f, pageBottom - h * 0.07f, spineX, pageBottom)
                }
                val rightPage = Path().apply {
                    moveTo(spineX, pageTop + h * 0.03f)
                    quadraticTo(w * 0.64f, pageTop - h * 0.03f, w * 0.75f, pageTop + h * 0.02f)
                    lineTo(w * 0.73f, pageBottom - h * 0.02f)
                    quadraticTo(w * 0.62f, pageBottom - h * 0.07f, spineX, pageBottom)
                }
                drawPath(leftPage, ink, style = Stroke(bold))
                drawPath(rightPage, ink, style = Stroke(bold))
                drawLine(inkLight, Offset(spineX, pageTop + h * 0.03f), Offset(spineX, pageBottom), hair)
                // 两页各四条竖排字线，右页最末行略短，像段落收尾。
                val rows = 4
                for (i in 0 until rows) {
                    val rightX = w * (0.60f - i * 0.065f)
                    drawLine(inkLight, Offset(rightX, pageTop + h * 0.10f), Offset(rightX, pageBottom - h * 0.12f), hair, StrokeCap.Round)
                    val leftX = w * (0.40f + i * 0.065f)
                    drawLine(inkLight, Offset(leftX, pageTop + h * 0.10f), Offset(leftX, pageBottom - h * (if (i == rows - 1) 0.22f else 0.12f)), hair, StrokeCap.Round)
                }
                // 朱砂印：落在右页上缘，打破全页墨线的静。
                drawRoundRect(
                    color = accent.copy(alpha = 0.88f),
                    topLeft = Offset(w * 0.565f, pageTop + h * 0.055f),
                    size = Size(w * 0.055f, h * 0.075f),
                    cornerRadius = CornerRadius(3f, 3f),
                )
            }

            OnboardingFocus.MAP -> {
                // 远山三重 + 金日 + 罗盘：地图主位的「山河可读」意象。
                val horizon = h * 0.70f
                fun mountainPath(points: List<Pair<Float, Float>>): Path = Path().apply {
                    moveTo(w * points.first().first, horizon)
                    points.forEach { (x, y) -> lineTo(w * x, h * y) }
                    lineTo(w * points.last().first, horizon)
                    close()
                }
                val far = mountainPath(listOf(0.22f to 0.52f, 0.34f to 0.36f, 0.44f to 0.48f, 0.54f to 0.32f, 0.68f to 0.50f, 0.78f to 0.42f))
                drawPath(far, inkLight.copy(alpha = 0.20f))
                drawPath(far, inkLight, style = Stroke(hair))
                val near = mountainPath(listOf(0.27f to 0.58f, 0.40f to 0.44f, 0.50f to 0.56f, 0.62f to 0.40f, 0.74f to 0.58f))
                drawPath(near, ink.copy(alpha = 0.10f))
                drawPath(near, ink, style = Stroke(bold))
                drawLine(inkLight, Offset(w * 0.22f, horizon), Offset(w * 0.78f, horizon), hair, StrokeCap.Round)
                // 金日：远山之上的一轮暖金。
                drawCircle(gold, radius = w * 0.045f, center = Offset(w * 0.68f, h * 0.27f))
                // 罗盘：左下角小圆 + 十字指针，暗示可定位、可读图。
                val compass = Offset(w * 0.31f, h * 0.63f)
                drawCircle(paperColor(palette), radius = w * 0.075f, center = compass)
                drawCircle(ink, radius = w * 0.075f, center = compass, style = Stroke(bold))
                drawLine(accent, Offset(compass.x, compass.y - w * 0.045f), Offset(compass.x, compass.y + w * 0.045f), bold, StrokeCap.Round)
                drawLine(inkLight, Offset(compass.x - w * 0.045f, compass.y), Offset(compass.x + w * 0.045f, compass.y), hair, StrokeCap.Round)
            }
        }
    }
}

/** 书脊排布参数：left / width / top 均为画布宽高比例。 */
private data class BookSpec(val left: Float, val width: Float, val top: Float)

/** 纸面色：插画里用于遮挡线段，仍随皮肤色板走。 */
private fun paperColor(palette: SkinPalette): Color = Color(palette.paperRaised)
