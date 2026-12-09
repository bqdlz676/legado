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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin

/** 加载失败可重试：读取 / 解析 / 拉取失败且仍可再次尝试时出现；必须区分「可重试」与「不可重试」，不可重试不给重试键，避免点了无效。 */
@Composable
fun RetryableErrorState(
    modifier: Modifier = Modifier,
    title: String = "暂时无法查看",
    reason: String? = null,
    description: String? = null,
    retryable: Boolean = true,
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
        label = "retryErrorRise",
    )
    val alphaAnimated by animateFloatAsState(
        targetValue = 1f,
        animationSpec = StateBlockMotion.fadeIn(motion),
        label = "retryErrorFade",
    )

    val resolvedDescription = description
        ?: reason?.takeIf { it.isNotBlank() }
        ?: "数据缺失或读取失败，可重试一次；本机留存的最近内容仍可翻阅"

    Column(
        modifier
            .fillMaxSize()
            .background(Color(palette.paperBase))
            .graphicsLayer(alpha = alphaAnimated, translationY = riseAnimated)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ErrorMedallion()

        if (title.isNotBlank()) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = Color(palette.warn),
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                ),
            )
        }

        if (resolvedDescription.isNotBlank()) {
            BasicText(
                text = resolvedDescription,
                style = TextStyle(
                    color = Color(palette.textSecondary),
                    fontFamily = FontFamily.Serif,
                    fontSize = 13.sp,
                ),
            )
        }

        // 仅在可重试且显式传入回调时放行重试键；不可重试态不渲染幽灵键。
        if (retryable && !actionLabel.isNullOrBlank() && onAction != null) {
            RetryButton(label = actionLabel, onClick = onAction)
        }
    }
}

/** 失败徽记：朱砂断环 + 中央一道短裂，表达读取链路中断；不可重试态同样落此徽记，只是不出键。 */
@Composable
private fun ErrorMedallion() {
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .size(56.dp)
            .background(Color(palette.paperRaised), CircleShape)
            .border(1.dp, Color(palette.gold1), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(28.dp)) {
            val ringStroke = Stroke(width = RING_STROKE_DP.dp.toPx(), cap = StrokeCap.Round)
            val inset = size.minDimension * 0.18f
            drawArc(
                color = Color(palette.warn),
                startAngle = RING_GAP_START_ANGLE,
                sweepAngle = RING_SWEEP_ANGLE,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - inset * 2, size.height - inset * 2),
                style = ringStroke,
            )
            // 中央短裂：断环内再落一道斜裂，强化「读取中断」。
            drawLine(
                Color(palette.warn),
                start = Offset(size.width * 0.42f, size.height * 0.38f),
                end = Offset(size.width * 0.58f, size.height * 0.62f),
                strokeWidth = ringStroke.width,
                cap = StrokeCap.Round,
            )
        }
    }
}

/** 重试键：强调实心底；重试是独立动作键，不依赖块体事件闸。 */
@Composable
private fun RetryButton(label: String, onClick: () -> Unit) {
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .background(Color(palette.accent), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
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

/** 断环描边宽度 dp：与空态卡断环同口径，细描边不糊成块。 */
private const val RING_STROKE_DP: Float = 1.5f

/** 断口起角：正上方 6° 缺口，起角 273°、顺时针扫 354°（对齐离线断环口径）。 */
private const val RING_GAP_START_ANGLE: Float = 273f
private const val RING_SWEEP_ANGLE: Float = 354f
