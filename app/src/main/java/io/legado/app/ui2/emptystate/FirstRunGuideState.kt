package io.legado.app.ui2.emptystate

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.modifier.inkGlow

/** 首次引导占位：全新安装、尚未添加任何典籍时的落地占位；必须给出欢迎语与浏览出口，引导用户完成第一步，而不是空列表。 */
@Composable
fun FirstRunGuideState(
    modifier: Modifier = Modifier,
    title: String = "欢迎翻阅",
    description: String? = "这里会汇编你添加的典籍与阅读轨迹",
    actionLabel: String? = "开始浏览",
    onAction: (() -> Unit)? = null,
) {
    val skin = LocalSkin.current
    val palette = skin.palette

    // 入场规格复用 [StateBlockMotion]；reduced 时位移 / 时长归一为 0，瞬切不抛异常。
    val motion = StateBlockMotion.rememberSpec(reduced = skin.motion.reduced)
    val riseAnimated by animateFloatAsState(
        targetValue = motion.riseOffsetPx.toFloat(),
        animationSpec = StateBlockMotion.riseSpring(motion),
        label = "firstRunRise",
    )
    val alphaAnimated by animateFloatAsState(
        targetValue = 1f,
        animationSpec = StateBlockMotion.fadeIn(motion),
        label = "firstRunFade",
    )

    // 暖金辉光呼吸：过渡钩子无条件注册；reduced 时取静止亮度，不跑循环。
    val transition = rememberInfiniteTransition(label = "firstRunHalo")
    val haloBreath by transition.animateFloat(
        initialValue = HALO_ALPHA_LOW,
        targetValue = HALO_ALPHA_HIGH,
        animationSpec = infiniteRepeatable(
            animation = tween(skin.motion.durationMedium.coerceAtLeast(1)),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "firstRun-halo",
    )
    val haloIntensity = if (skin.motion.reduced) HALO_ALPHA_STATIC else haloBreath

    Column(
        modifier
            .fillMaxSize()
            .background(Color(palette.paperBase))
            .graphicsLayer(alpha = alphaAnimated, translationY = riseAnimated)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        GuideMedallion(haloIntensity = haloIntensity)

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

/** 引导徽记：暖金辉光托底 + 实心金印；辉光强度吃呼吸值，reduced 时静止在中档亮度。 */
@Composable
private fun GuideMedallion(haloIntensity: Float) {
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .size(72.dp)
            .inkGlow(intensity = haloIntensity)
            .background(Color(palette.paperRaised), CircleShape)
            .border(1.dp, Color(palette.gold1), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(28.dp)) {
            drawCircle(
                Color(palette.gold1),
                radius = size.minDimension * 0.30f,
                center = Offset(size.width / 2f, size.height / 2f),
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

/** 辉光呼吸低档：呼吸循环起点，暖金辉光最淡。 */
private const val HALO_ALPHA_LOW: Float = 0.55f

/** 辉光呼吸高档：呼吸循环顶点，暖金辉光最亮。 */
private const val HALO_ALPHA_HIGH: Float = 1f

/** reduced 静止亮度：降级时辉光停在中档，不跑循环。 */
private const val HALO_ALPHA_STATIC: Float = 0.8f
