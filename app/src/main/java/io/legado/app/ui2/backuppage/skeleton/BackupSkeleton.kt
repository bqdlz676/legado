package io.legado.app.ui2.backuppage.skeleton

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
 * 备份页加载骨架：六行范围占位 + 一条动作条，低幅透明度呼吸。
 * 皮肤 motion.reduced 为 true 时静止不闪；否则时长取 medium 档，
 * 不跑粒子、不画真实开关与按钮。
 */
@Composable
fun BackupSkeleton(modifier: Modifier = Modifier) {
    val spec = LocalSkin.current
    val reduced = spec.motion.reduced

    val transition = rememberInfiniteTransition(label = "backup-skeleton")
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

    Column(
        modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        repeat(ROW_COUNT) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .background(Color(spec.palette.paperSunken).copy(alpha = pulseAlpha)),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(Color(spec.palette.paperSunken).copy(alpha = pulseAlpha)),
        )
        Box(
            Modifier
                .width(120.dp)
                .height(14.dp)
                .background(Color(spec.palette.paperSunken).copy(alpha = pulseAlpha)),
        )
    }
}

private const val ROW_COUNT = 6
private const val SKELETON_ALPHA_STATIC = 0.6f
private const val SKELETON_ALPHA_LOW = 0.45f
private const val SKELETON_ALPHA_HIGH = 0.75f
