package io.legado.app.ui2.emptystate

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin

/** 空目录：章节尚未解析成稿、目录接口返回空清单时出现；必须给占位与重试出口，不能让目录页整屏空白。 */
@Composable
fun EmptyTocState(
    modifier: Modifier = Modifier,
    title: String = "尚无目录",
    description: String? = "章节成稿后目录会自动生成",
    actionLabel: String? = "重试",
    onAction: (() -> Unit)? = null,
) {
    val skin = LocalSkin.current
    val palette = skin.palette

    // 入场规格复用 [StateBlockMotion]；reduced 时位移 / 时长归一为 0，瞬切不抛异常。
    val motion = StateBlockMotion.rememberSpec(reduced = skin.motion.reduced)
    val riseAnimated by animateFloatAsState(
        targetValue = motion.riseOffsetPx.toFloat(),
        animationSpec = StateBlockMotion.riseSpring(motion),
        label = "emptyTocRise",
    )
    val alphaAnimated by animateFloatAsState(
        targetValue = 1f,
        animationSpec = StateBlockMotion.fadeIn(motion),
        label = "emptyTocFade",
    )

    Column(
        modifier
            .fillMaxSize()
            .background(Color(palette.paperBase))
            .graphicsLayer(alpha = alphaAnimated, translationY = riseAnimated)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TocMedallion()

        if (title.isNotBlank()) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = Color(palette.textPrimary),
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                ),
            )
        }

        if (!description.isNullOrBlank()) {
            BasicText(
                text = description,
                style = TextStyle(
                    color = Color(palette.textSecondary),
                    fontFamily = FontFamily.Serif,
                    fontSize = 13.sp,
                ),
            )
        }

        if (!actionLabel.isNullOrBlank() && onAction != null) {
            ActionButton(label = actionLabel, onClick = onAction)
        }
    }
}

/** 目录徽记：三叠章节条线稿 + 一枚章节金标，表达「章节尚待成稿」。 */
@Composable
private fun TocMedallion() {
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .size(56.dp)
            .background(Color(palette.paperRaised), CircleShape)
            .border(1.dp, Color(palette.strokeStrong), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(28.dp)) {
            val line = 1.1.dp.toPx()
            val w = size.width
            val h = size.height
            val barColor = Color(palette.ink3)

            // 三叠长短不一的章节条，自上而下递减。
            val widths = listOf(0.72f, 0.58f, 0.44f)
            widths.forEachIndexed { index, fraction ->
                val top = h * (0.20f + index * 0.24f)
                drawRect(
                    barColor,
                    topLeft = Offset(w * 0.18f, top),
                    size = Size(w * fraction, h * 0.12f),
                    style = Stroke(line),
                )
            }

            // 章节金标：压在首条右端，暖金一点。
            drawCircle(
                Color(palette.gold1),
                radius = w * 0.07f,
                center = Offset(w * 0.80f, h * 0.26f),
            )
        }
    }
}

/** 描金动作键：浮起纸面 + 描金细边；回调由上层上抛。 */
@Composable
private fun ActionButton(label: String, onClick: () -> Unit) {
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .background(Color(palette.paperRaised), CircleShape)
            .border(1.dp, Color(palette.gold1), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = Color(palette.textPrimary),
                fontFamily = FontFamily.Serif,
                fontSize = 14.sp,
            ),
        )
    }
}
