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

/** 空书架：书架首次为空、导入被清空或筛选归零时，屏上必须给出可读占位与下一步出口，不留空白页。 */
@Composable
fun EmptyShelfState(
    modifier: Modifier = Modifier,
    title: String = "书架还空着",
    description: String? = "把典籍导入书架，或联网检索后添加",
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val skin = LocalSkin.current
    val palette = skin.palette

    // 入场规格复用 [StateBlockMotion]；reduced 时位移 / 时长归一为 0，瞬切不抛异常。
    val motion = StateBlockMotion.rememberSpec(reduced = skin.motion.reduced)
    val riseAnimated by animateFloatAsState(
        targetValue = motion.riseOffsetPx.toFloat(),
        animationSpec = StateBlockMotion.riseSpring(motion),
        label = "emptyShelfRise",
    )
    val alphaAnimated by animateFloatAsState(
        targetValue = 1f,
        animationSpec = StateBlockMotion.fadeIn(motion),
        label = "emptyShelfFade",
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
        ShelfMedallion()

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

/** 空架徽记：浮起纸面圆徽 + 描金细边，内部线稿画空书架与落定金点。 */
@Composable
private fun ShelfMedallion() {
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .size(56.dp)
            .background(Color(palette.paperRaised), CircleShape)
            .border(1.dp, Color(palette.gold1), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(28.dp)) {
            val line = 1.1.dp.toPx()
            val w = size.width
            val h = size.height
            val postColor = Color(palette.ink3)
            val spineColor = Color(palette.ink4)

            // 两侧立柱 + 层板：空架骨架，三态共用的极简线稿。
            drawLine(postColor, Offset(w * 0.12f, h * 0.22f), Offset(w * 0.12f, h * 0.78f), strokeWidth = line)
            drawLine(postColor, Offset(w * 0.88f, h * 0.22f), Offset(w * 0.88f, h * 0.78f), strokeWidth = line)
            drawLine(postColor, Offset(w * 0.10f, h * 0.78f), Offset(w * 0.90f, h * 0.78f), strokeWidth = line)

            // 两笔极淡书脊轮廓，提示「架上还空着」。
            drawRect(
                spineColor,
                topLeft = Offset(w * 0.28f, h * 0.46f),
                size = Size(w * 0.12f, h * 0.32f),
                style = Stroke(line),
            )
            drawRect(
                spineColor,
                topLeft = Offset(w * 0.54f, h * 0.40f),
                size = Size(w * 0.12f, h * 0.38f),
                style = Stroke(line),
            )

            // 落定金点：暖金一点，压在空架右上角。
            drawCircle(Color(palette.gold1), radius = w * 0.07f, center = Offset(w * 0.76f, h * 0.34f))
        }
    }
}

/** 描金动作键：浮起纸面 + 描金细边；回调由上层上抛，空文案不渲染。 */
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
