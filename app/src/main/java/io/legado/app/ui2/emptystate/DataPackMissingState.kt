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

/** 数据包未安装：典籍 / 字体 / 语音等数据包尚未下载或被移除时出现；必须指明缺的是数据包并给出下载出口，不能静默落到空列表。 */
@Composable
fun DataPackMissingState(
    modifier: Modifier = Modifier,
    title: String = "数据包未安装",
    description: String? = "典籍、字体或语音数据包尚未下载，安装后即可使用",
    actionLabel: String? = "去下载",
    onAction: (() -> Unit)? = null,
) {
    val skin = LocalSkin.current
    val palette = skin.palette

    // 入场规格复用 [StateBlockMotion]；reduced 时位移 / 时长归一为 0，瞬切不抛异常。
    val motion = StateBlockMotion.rememberSpec(reduced = skin.motion.reduced)
    val riseAnimated by animateFloatAsState(
        targetValue = motion.riseOffsetPx.toFloat(),
        animationSpec = StateBlockMotion.riseSpring(motion),
        label = "dataPackRise",
    )
    val alphaAnimated by animateFloatAsState(
        targetValue = 1f,
        animationSpec = StateBlockMotion.fadeIn(motion),
        label = "dataPackFade",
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
        PackMedallion()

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

/** 数据包徽记：线稿包裹方盒 + 盒面金印；盒体未封，表达「数据包待下载安装」。 */
@Composable
private fun PackMedallion() {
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
            val boxColor = Color(palette.ink3)

            // 盒体轮廓：竖长方形包裹。
            drawRect(
                boxColor,
                topLeft = Offset(w * 0.24f, h * 0.22f),
                size = Size(w * 0.52f, h * 0.56f),
                style = Stroke(line),
            )
            // 盒盖折线：上沿向内收。
            drawLine(boxColor, Offset(w * 0.24f, h * 0.36f), Offset(w * 0.76f, h * 0.36f), strokeWidth = line)

            // 盒面金印：暖金方印，压在盒心。
            drawRect(
                Color(palette.gold1),
                topLeft = Offset(w * 0.40f, h * 0.46f),
                size = Size(w * 0.20f, h * 0.20f),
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
