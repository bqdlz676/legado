package io.legado.app.ui.components.dialog

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.ComponentTokens

/**
 * 等待遮罩（旧 `dialog_wait` / `WaitDialog` 重写）。
 *
 * 视觉口径：茶玻磨砂遮罩压暗背景；居中是三个竖排云灰小点依次亮灭，600ms 一整圈循环，
 * 不放菊花 / 环形进度（切片-15「加载指示器：三个竖排云灰小点依次亮灭 600ms 循环，不放菊花」）。
 * 点数、循环时长均取自全局 [ComponentPalette]，不在组件内另造数值。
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
            DotsLoader(Modifier.size(44.dp))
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
 * 三点竖排依次亮灭：云灰圆点，单点相位 = 整圈时长 ÷ 点数；第 i 点延迟 i · 相位起亮，
 * Restart 循环铺满 [ComponentPalette.LOADER_DOT_CYCLE_MS] 一整圈。
 * 点数固定取 [ComponentPalette.LOADER_DOT_COUNT]（3），逐点挂动画委托，不在循环内调 Composable。
 */
@Composable
private fun DotsLoader(modifier: Modifier) {
    val phaseMs = ComponentPalette.LOADER_DOT_CYCLE_MS / ComponentPalette.LOADER_DOT_COUNT
    val transition = rememberInfiniteTransition(label = "waitDots")
    val alpha0 by transition.animateFloat(
        initialValue = IDLE_ALPHA,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = phaseMs, delayMillis = 0, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "waitDot0",
    )
    val alpha1 by transition.animateFloat(
        initialValue = IDLE_ALPHA,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = phaseMs, delayMillis = phaseMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "waitDot1",
    )
    val alpha2 by transition.animateFloat(
        initialValue = IDLE_ALPHA,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = phaseMs, delayMillis = 2 * phaseMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "waitDot2",
    )
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DotDot(alpha0)
        Spacer(Modifier.height(10.dp))
        DotDot(alpha1)
        Spacer(Modifier.height(10.dp))
        DotDot(alpha2)
    }
}

/** 单粒云灰圆点；透明度由序列相位传入。 */
@Composable
private fun DotDot(alpha: Float) {
    Canvas(Modifier.size(6.dp)) {
        drawCircle(
            color = ComponentTokens.colorDivider.copy(alpha = alpha),
            radius = 3.dp.toPx(),
            center = Offset(size.width / 2f, size.height / 2f),
        )
    }
}

/** 未亮时点的常驻透明度，避免三点全灭时出现空白。 */
private const val IDLE_ALPHA: Float = 0.25f
