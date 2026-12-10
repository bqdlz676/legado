package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import io.legado.app.help.candlelight.CandlelightParams
import io.legado.app.ui.components.ComponentTokens
import kotlin.math.hypot
import kotlin.random.Random

/**
 * 烛光叠层（Compose 特效层）：左上暖光径向渐变 + 右下暗角薄纱 + 可选纸面颗粒。
 *
 * 图层位置（自底向上，对齐 R6 图层口径）：引擎自绘 View → 文字面 [InkTextPageSurface] →
 * 页眉页脚 [InkChromeOverlay] → 本烛光叠层 → 手势遮罩层 → 气泡层 → 底栏。
 * 本层只画背景氛围，不注册任何 pointerInput，点击 / 翻页手势全部透传下层。
 *
 * 不变式：
 *  - 颜色只取 [ComponentTokens] / [InkTokens] 既有 token，不在本件内联裸色值；
 *  - 强度 / 暖度 / 暗角 / 颗粒全部由 [CandlelightParams] 归一化后的纯数值驱动，渲染层不再判边界；
 *  - [CandlelightParams.enabled] 为 false 时直接 return，不挂绘制修饰符，叠层零开销。
 */
@Composable
fun CandlelightOverlay(
    params: CandlelightParams,
    modifier: Modifier = Modifier,
) {
    if (!params.enabled) return

    // 暖度在暖金与古铜两个既有 token 之间插值，不自拟色温 hex。
    val warmColor = lerp(ComponentTokens.brandGold, ComponentTokens.brandCopper, params.warmth)

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val diagonal = hypot(size.width, size.height)
                val glowRadius = diagonal * InkTokens.CANDLELIGHT_RADIUS_RATIO

                // 左上烛光：暖金辉光自左上角径向淡出，峰值透明度随亮度调制。
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(
                            warmColor.copy(alpha = InkTokens.CANDLELIGHT_ALPHA * params.brightness),
                            warmColor.copy(alpha = 0f),
                        ),
                        center = Offset(0f, 0f),
                        radius = glowRadius,
                    ),
                )

                // 右下暗角：墨褐薄纱自右下角径向压暗，强度随暗角参数调制。
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(
                            ComponentTokens.textSecondary.copy(
                                alpha = InkTokens.CORNER_SHADE_ALPHA * params.vignette,
                            ),
                            ComponentTokens.textSecondary.copy(alpha = 0f),
                        ),
                        center = Offset(size.width, size.height),
                        radius = glowRadius,
                    ),
                )

                // 可选颗粒：固定种子细点，跨组合稳定不闪烁；grain=0 不画。
                if (params.grain > 0f) {
                    val rand = Random(CANDLELIGHT_GRAIN_SEED)
                    val grid = InkTokens.NOISE_GRID_DP.dp.toPx().coerceAtLeast(1f)
                    var y = 0f
                    while (y < size.height) {
                        var x = 0f
                        while (x < size.width) {
                            if (rand.nextFloat() < GRAIN_PROBABILITY) {
                                val alpha = InkTokens.NOISE_ALPHA * params.grain * rand.nextFloat()
                                drawCircle(
                                    color = ComponentTokens.textPrimary.copy(alpha = alpha),
                                    radius = 1f + 0.6f * rand.nextFloat(),
                                    center = Offset(x + grid / 2f, y + grid / 2f),
                                )
                            }
                            x += grid
                        }
                        y += grid
                    }
                }
            },
    )
}

/** 烛光档位 → 叠层参数映射：仅 [ReaderTheme.CANDLELIGHT] 档位出暖光，其余档位恒等不画。 */
internal fun ReaderTheme.toCandlelightParams(): CandlelightParams =
    if (this == ReaderTheme.CANDLELIGHT) {
        CandlelightParams.normalize(
            enabled = true,
            brightness = CandlelightParams.DEFAULT_BRIGHTNESS,
            warmth = CandlelightParams.DEFAULT_WARMTH,
            vignette = CandlelightParams.DEFAULT_VIGNETTE,
            grain = if (paperGrain) CandlelightParams.DEFAULT_GRAIN else CandlelightParams.MIN,
        )
    } else {
        CandlelightParams.disabled()
    }

private const val CANDLELIGHT_GRAIN_SEED: Long = 73021041L
private const val GRAIN_PROBABILITY: Float = 0.28f
