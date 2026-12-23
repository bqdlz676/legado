package io.legado.app.ui2.shelfpage.skeleton

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
 * 加载骨架：一排高低不等的书脊占位条。皮肤动效 [io.legado.app.ui2.skin.model.SkinMotion.reduced]
 * 为 true 时静止不闪；否则做一次低幅透明度呼吸，时长取 medium 档。
 */
@Composable
fun ShelfSkeleton(modifier: Modifier = Modifier) {
    val spec = LocalSkin.current
    val reduced = spec.motion.reduced

    // 过渡钩子无条件注册；reduced 时只取静止透明度，不跑呼吸。
    val transition = rememberInfiniteTransition(label = "shelf-skeleton")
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

    Row(
        modifier.padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SKELETON_HEIGHTS_DP.forEach { h ->
            Box(
                Modifier
                    .width(28.dp)
                    .height(h.dp)
                    .background(Color(spec.palette.paperSunken).copy(alpha = pulseAlpha)),
            )
        }
    }
}

private val SKELETON_HEIGHTS_DP = listOf(120, 138, 110, 130, 118, 140, 112, 126)

private const val SKELETON_ALPHA_STATIC = 0.6f
private const val SKELETON_ALPHA_LOW = 0.45f
private const val SKELETON_ALPHA_HIGH = 0.75f
