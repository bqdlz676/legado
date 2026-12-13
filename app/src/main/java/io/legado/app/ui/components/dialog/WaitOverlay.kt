package io.legado.app.ui.components.dialog

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens

/**
 * 等待遮罩（旧 `dialog_wait` / `WaitDialog` 重写）。
 *
 * 视觉口径：茶玻磨砂遮罩压暗背景，居中一枚暖金环形进度——轨道取细分隔线，主动弧取暖金
 * `brandGold`，外圈叠一层 30% 暖金辉光 `colorGlow` 做光晕；不直接套默认 CircularProgressIndicator。
 * 〔规格依据〕视觉验收清单「暖金辉光族」：暖金只做填充 / 描边 / 辉光 / 进度环，不承载文字。
 *
 * 形参纪律：只收提示文案；不接 Context / ViewModel / SP / DAO / 位图。
 *
 * @param message 等待提示文案（旧 `tv_msg`）
 */
@Composable
fun WaitOverlay(
    message: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ComponentTokens.bgOverlay),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GoldRingProgress(Modifier.size(44.dp))
            Spacer(Modifier.height(16.dp))
            BasicText(
                message,
                style = TextStyle(
                    // R78：遮罩压在浅底活动页上，茶褐次级在遮罩浅纸仅 2.43 不达 3.0；前景改深墨（5.55）。
                    color = ComponentTokens.textPrimary,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
    }
}

/**
 * 暖金环形进度：轨道整圆 + 240° 主动弧，匀速旋转一圈 1000ms；辉光弧在外圈低透明度叠加。
 * 弧长 / 转速取自组件时长档，不另造曲线。
 */
@Composable
private fun GoldRingProgress(modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "waitRing")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
        ),
        label = "waitRingAngle",
    )
    Canvas(modifier = modifier) {
        val trackStroke = 3.dp.toPx()
        val glowStroke = 7.dp.toPx()
        val inset = glowStroke / 2f
        val diameter = size.minDimension - glowStroke
        val topLeft = Offset(inset, inset)
        val arcSize = Size(diameter, diameter)

        // 辉光外圈：暖金 30%，先于主动弧绘制垫底
        drawArc(
            color = ComponentTokens.colorGlow,
            startAngle = angle,
            sweepAngle = 240f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(
                width = glowStroke,
                cap = StrokeCap.Round,
            ),
        )
        // 轨道：细分隔线整圆
        drawCircle(
            color = ComponentTokens.colorDivider,
            style = Stroke(width = trackStroke),
        )
        // 主动弧：暖金
        drawArc(
            color = ComponentTokens.brandGold,
            startAngle = angle,
            sweepAngle = 240f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(
                width = trackStroke,
                cap = StrokeCap.Round,
            ),
        )
    }
}
