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
import androidx.compose.foundation.layout.fillMaxWidth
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
import io.legado.app.ui2.skin.modifier.frostedGlass

/** 网络断开：设备离线或链路中断时出现；必须与普通失败分档，说明「已缓存内容仍可翻阅」并给出重试连接出口。 */
@Composable
fun OfflineState(
    modifier: Modifier = Modifier,
    title: String = "当前断网",
    description: String? = "书架仅展示已缓存书籍，联网后自动同步；已缓存的书仍可正常阅读",
    actionLabel: String? = "重试连接",
    onAction: (() -> Unit)? = null,
) {
    val skin = LocalSkin.current
    val palette = skin.palette

    // 入场规格复用 [StateBlockMotion]；reduced 时位移 / 时长归一为 0，瞬切不抛异常。
    val motion = StateBlockMotion.rememberSpec(reduced = skin.motion.reduced)
    val riseAnimated by animateFloatAsState(
        targetValue = motion.riseOffsetPx.toFloat(),
        animationSpec = StateBlockMotion.riseSpring(motion),
        label = "offlineRise",
    )
    val alphaAnimated by animateFloatAsState(
        targetValue = 1f,
        animationSpec = StateBlockMotion.fadeIn(motion),
        label = "offlineFade",
    )

    Column(
        modifier
            .fillMaxSize()
            .background(Color(palette.paperBase))
            .graphicsLayer(alpha = alphaAnimated, translationY = riseAnimated)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier
                .frostedGlass(cornerRadius = 16.dp)
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OfflineMedallion()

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
                RetryButton(label = actionLabel, onClick = onAction)
            }
        }
    }
}

/** 断网徽记：朱砂断环，断口朝上的不闭合描边，表达链路 / 数据缺口。 */
@Composable
private fun OfflineMedallion() {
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
        }
    }
}

/** 重试键：强调实心底；断网重试是独立动作键，不依赖块体事件闸。 */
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
