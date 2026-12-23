package io.legado.app.ui2.detail.skeleton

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 详情页加载骨架：在 [io.legado.app.ui2.detail.state.DetailUiState.Loading] 态渲染。
 *
 * 布局与就绪态同量级：左封面块 + 右侧标题 / 作者条，下方三行简介灰条；
 * 磨砂块透明度走呼吸循环（[rememberInfiniteTransition] 无限过渡，0.55f ↔ 0.9f），
 * `motion.reduced` 为 true 时呼吸静止在 0.8f，不跑循环。
 * 取色只走色板：灰槽 `paperSunken`，衬底 `paperBase`，不硬编码色值。
 */
@Composable
fun DetailSkeleton(modifier: Modifier = Modifier) {
    val spec = LocalSkin.current

    val transition = rememberInfiniteTransition(label = "detail-skeleton-breath")
    val breath by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "detail-skeleton-alpha",
    )
    val alpha = if (spec.motion.reduced) 0.8f else breath

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(spec.palette.paperBase))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                Modifier
                    .size(96.dp)
                    .background(Color(spec.palette.paperSunken), RoundedCornerShape(10.dp)),
            )
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SkeletonBar(fraction = 0.6f, height = 20.dp, alpha = alpha)
                SkeletonBar(fraction = 0.4f, height = 14.dp, alpha = alpha)
            }
        }
        repeat(3) { index ->
            val fraction = when (index) {
                0 -> 1f
                1 -> 0.86f
                else -> 0.55f
            }
            SkeletonBar(fraction = fraction, height = 14.dp, alpha = alpha)
        }
    }
}

/** 单根磨砂灰条：宽度按 [fraction] 占满栏宽，透明度吃呼吸值。 */
@Composable
private fun SkeletonBar(fraction: Float, height: Dp, alpha: Float) {
    val spec = LocalSkin.current
    Box(
        Modifier
            .fillMaxWidth(fraction)
            .height(height)
            .background(
                Color(spec.palette.paperSunken).copy(alpha = alpha),
                RoundedCornerShape(4.dp),
            ),
    )
}
