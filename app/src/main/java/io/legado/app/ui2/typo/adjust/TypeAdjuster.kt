package io.legado.app.ui2.typo.adjust

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin
import kotlin.math.roundToInt

/**
 * 字号调节滑杆：范围 [SCALE_MIN]..[SCALE_MAX]，步进 [STEP]；
 * 拇指跟随用皮肤弹簧参数（刚度 / 阻尼取 `motion`），不引 material3 组件。
 * 颜色全部取自当前皮肤色板，组件内不硬编码。
 */
@Composable
fun TypeAdjuster(
    scale: Float,
    onScale: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val fraction = ((scale - SCALE_MIN) / (SCALE_MAX - SCALE_MIN)).coerceIn(0f, 1f)
    val animFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = spring(
            stiffness = spec.motion.springStiffness,
            dampingRatio = spec.motion.springDamping,
        ),
        label = "type-adjuster-thumb",
    )
    val density = LocalDensity.current
    val thumbSize = 22.dp
    val thumbPx = with(density) { thumbSize.toPx() }

    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = "小",
            style = TextStyle(color = Color(spec.palette.textTertiary)),
        )
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .height(28.dp)
                .background(
                    Color(spec.palette.paperSunken),
                    RoundedCornerShape(14.dp),
                )
                .pointerInput(Unit) {
                    val trackWidth = size.width.toFloat()
                    fun emit(x: Float) {
                        val f = (x / trackWidth).coerceIn(0f, 1f)
                        onScale(snap(SCALE_MIN + f * (SCALE_MAX - SCALE_MIN)))
                    }
                    detectTapGestures { offset -> emit(offset.x) }
                    detectDragGestures { change, _ -> emit(change.position.x) }
                },
        ) {
            val trackWidth = constraints.maxWidth.toFloat()
            val thumbOffset = (trackWidth - thumbPx) * animFraction
            Box(
                Modifier
                    .size(thumbSize)
                    .align(Alignment.CenterStart)
                    .graphicsLayer { translationX = thumbOffset }
                    .background(Color(spec.palette.accent), CircleShape),
            )
        }
        BasicText(
            text = "大",
            style = TextStyle(color = Color(spec.palette.textTertiary)),
        )
    }
}

/** 步进吸附：按 [STEP] 取整后夹回合法区间，末位归整避免浮点漂移。 */
private fun snap(value: Float): Float {
    val stepped = (value / STEP).roundToInt() * STEP
    val clamped = stepped.coerceIn(SCALE_MIN, SCALE_MAX)
    return (clamped * 10).roundToInt() / 10f
}

private const val SCALE_MIN = 0.8f
private const val SCALE_MAX = 1.6f
private const val STEP = 0.1f
