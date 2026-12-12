package io.legado.app.ui.components.material

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.EasternTokens

/**
 * 暖金辉光材质：三层径向衰减叠加（外层柔光 / 中层暖雾 / 内层亮芯），光由核心向外逐圈衰减，
 * 不做硬边描边、不用实心圆块冒充光晕。
 *
 * 三层口径（半径与强度档位收口 [MaterialTokens]）：
 *  1. 外层：`colorGlow` 基准色，半径覆盖整面，0f → 0.55f → 1f 三段衰减到透明；
 *  2. 中层：`goldGlow` 暖金微光，半径 0.66 短边，核心到边缘淡出；
 *  3. 内层：暖金亮芯，半径 0.34 短边，弱金压在内容正后方。
 *
 * 颜色全部回既有 token 单源；强度 [intensity] 0f..2f，基准 1f。
 *
 * @param modifier 外层修饰。
 * @param intensity 辉光强度（≥0），超出 2f 截断。
 * @param content 辉光之上的内容槽。
 */
@Composable
fun WarmGoldGlow(
    modifier: Modifier = Modifier,
    intensity: Float = 1f,
    content: @Composable () -> Unit,
) {
    val base = ComponentTokens.colorGlow
    val mid = EasternTokens.goldGlow
    val core = EasternTokens.gold
    Box(
        modifier = modifier.drawWithCache {
            val scale = intensity.coerceIn(0f, 2f)
            val center = Offset(size.width / 2f, size.height / 2f)
            val short = size.minDimension

            val outer = Brush.radialGradient(
                colorStops = listOf(
                    0f to base.copy(alpha = base.alpha * MaterialTokens.GLOW_OUTER_ALPHA * scale),
                    0.55f to base.copy(alpha = base.alpha * MaterialTokens.GLOW_OUTER_ALPHA * 0.4f * scale),
                    1f to Color.Transparent,
                ),
                center = center,
                radius = short * MaterialTokens.GLOW_OUTER_RADIUS,
            )
            val midBrush = Brush.radialGradient(
                colorStops = listOf(
                    0f to mid.copy(alpha = mid.alpha * MaterialTokens.GLOW_MID_ALPHA * scale),
                    1f to Color.Transparent,
                ),
                center = center,
                radius = short * MaterialTokens.GLOW_MID_RADIUS,
            )
            val coreBrush = Brush.radialGradient(
                colorStops = listOf(
                    0f to core.copy(
                        alpha = MaterialTokens.GLOW_CORE_GOLD_ALPHA * MaterialTokens.GLOW_CORE_ALPHA * scale,
                    ),
                    1f to Color.Transparent,
                ),
                center = center,
                radius = short * MaterialTokens.GLOW_CORE_RADIUS,
            )

            onDrawBehind {
                drawRect(outer)
                drawRect(midBrush)
                drawRect(coreBrush)
            }
        },
    ) {
        content()
    }
}
