package io.legado.app.ui2.importpage.skeleton

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 导入页加载骨架：若干条目占位行 + 徽标占位，整体低幅透明度呼吸。
 *
 * 皮肤动效 [io.legado.app.ui2.skin.model.SkinMotion.reduced] 为 true 时静止不闪；
 * 骨架不画文件名、不画格式徽标文字，避免与就绪态串色。行数固定为 [ROW_COUNT]。
 */
@Composable
fun ImportSkeleton(modifier: Modifier = Modifier) {
    val spec = LocalSkin.current
    val reduced = spec.motion.reduced

    val transition = rememberInfiniteTransition(label = "import-skeleton")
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
        modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(ROW_COUNT) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(LINE_HEIGHT_DP.dp)
                            .background(base),
                    )
                    Box(
                        Modifier
                            .fillMaxWidth(0.6f)
                            .height(LINE_HEIGHT_DP.dp)
                            .background(base),
                    )
                }
                Box(
                    Modifier
                        .height(BADGE_DP.dp)
                        .weight(0.25f)
                        .background(base),
                )
            }
        }
    }
}

private const val ROW_COUNT = 5
private const val LINE_HEIGHT_DP = 12
private const val BADGE_DP = 20
private const val SKELETON_ALPHA_STATIC = 0.6f
private const val SKELETON_ALPHA_LOW = 0.45f
private const val SKELETON_ALPHA_HIGH = 0.75f
