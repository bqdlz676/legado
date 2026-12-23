package io.legado.app.ui2.settingspage.skeleton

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
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 设置加载骨架（落文语言）：三组占位，每组一条分组头 + 三条行条，低幅透明度呼吸。
 * 皮肤动效 [io.legado.app.ui2.skin.model.SkinMotion.reduced] 为 true 时静止不闪；
 * 否则时长取 medium 档，不跑粒子、不画真实条目。
 */
@Composable
fun SettingsSkeleton(modifier: Modifier = Modifier) {
    val spec = LocalSkin.current
    val reduced = spec.motion.reduced

    val transition = rememberInfiniteTransition(label = "settings-skeleton")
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
            .background(ComponentTokens.bgPage)
            .padding(ComponentTokens.spaceMd),
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd),
    ) {
        repeat(GROUP_COUNT) {
            Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs)) {
                Box(
                    Modifier
                        .width(96.dp)
                        .height(14.dp)
                        .background(shade(pulseAlpha)),
                )
                repeat(ROW_COUNT) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(20.dp)
                            .background(shade(pulseAlpha)),
                    )
                }
            }
        }
    }
}

/** 骨架条底色：骨架灰叠呼吸透明度；纸底上的占位条不喧宾夺主。 */
private fun shade(alpha: Float): Color =
    ComponentTokens.skeletonShade.copy(alpha = alpha)

private const val GROUP_COUNT = 3
private const val ROW_COUNT = 3
private const val SKELETON_ALPHA_STATIC = 0.6f
private const val SKELETON_ALPHA_LOW = 0.45f
private const val SKELETON_ALPHA_HIGH = 0.75f
