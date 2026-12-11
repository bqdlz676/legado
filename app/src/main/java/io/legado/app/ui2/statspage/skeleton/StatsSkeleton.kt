package io.legado.app.ui2.statspage.skeleton

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 统计页加载骨架：三张汇总卡占位条 + 一排热度格占位，整体低幅透明度呼吸。
 * 皮肤动效 [io.legado.app.ui2.skin.model.SkinMotion.reduced] 为 true 时静止不闪；
 * 否则呼吸时长取 medium 档。骨架不画数字、不画折线，避免与就绪态串色。
 */
@Composable
fun StatsSkeleton(modifier: Modifier = Modifier) {
    val spec = LocalSkin.current
    val reduced = spec.motion.reduced

    // 过渡钩子无条件注册；reduced 时只取静止透明度，不跑呼吸。
    val transition = rememberInfiniteTransition(label = "stats-skeleton")
    val animatedAlpha by transition.animateFloat(
        initialValue = SKELETON_ALPHA_LOW,
        targetValue = SKELETON_ALPHA_HIGH,
        animationSpec = infiniteRepeatable(
            animation = tween(spec.motion.durationMedium.coerceAtLeast(1)),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeleton-alpha",
    )
    val pulseAlpha = if (reduced) SKELETON_ALPHA_STATIC else animatedAlpha
    val base = Color(spec.palette.paperSunken).copy(alpha = pulseAlpha)

    Column(
        modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(3) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(CARD_HEIGHT_DP.dp)
                        .background(base),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(GAP_DP.dp)) {
            repeat(CELL_COUNT) {
                Box(
                    Modifier
                        .width(CELL_DP.dp)
                        .height(CELL_DP.dp)
                        .background(base),
                )
            }
        }
    }
}

private const val CARD_HEIGHT_DP = 88
private const val CELL_DP = 12
private const val GAP_DP = 2
private const val CELL_COUNT = 21

private const val SKELETON_ALPHA_STATIC = 0.6f
private const val SKELETON_ALPHA_LOW = 0.45f
private const val SKELETON_ALPHA_HIGH = 0.75f
