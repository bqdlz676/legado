package io.legado.app.ui.components.material

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 暖金辉光材质：三层径向衰减叠加（外层柔光 / 中层暖雾 / 内层亮芯），光由核心向外逐圈衰减，
 * 不做硬边描边、不用实心圆块冒充光晕。
 *
 * 三层口径（半径与强度档位收口 [MaterialTokens]）：
 *  1. 外层：`palette.glowWarm` 暖辉光基准槽，半径覆盖整面，0f → 0.55f → 1f 三段衰减到透明；
 *  2. 中层：`palette.gold2` 描金二阶暖金微光，半径 0.66 短边，核心到边缘淡出；
 *  3. 内层：`palette.gold1` 描金一阶亮芯，半径 0.34 短边，弱金压在内容正后方。
 *
 * 取色口径：三层色全部从 [LocalSkin.current] 当前皮肤色板槽位读取，不钉死静态色；
 * 换肤触发重组 → 辉光随当前皮肤走。强度 [intensity] 0f..2f，基准 1f。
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
    // 皮肤色板组合期只读一次：缺省回落绢帛墨金、未提供皮肤不抛异常；不进绘制回调重复取。
    val palette = LocalSkin.current.palette
    // 外层基准：暖辉光槽 glowWarm（自带半透），替换旧 ComponentTokens.colorGlow；槽位随皮肤切换。
    val base = Color(palette.glowWarm)
    // 中层暖雾：描金二阶 gold2，替换旧 EasternTokens.goldGlow 的金底；弱金微光档位由下方系数保留。
    val mid = Color(palette.gold2)
    // 内层亮芯：描金一阶 gold1，替换旧 EasternTokens.gold；弱金压在内容正后方，不抢前景金饰。
    val core = Color(palette.gold1)
    Box(
        modifier = modifier.drawWithCache {
            // 强度夹档 0f..2f：超出截断，避免呼吸动画把辉光拉过饱和；档位与旧件逐条一致。
            val scale = intensity.coerceIn(0f, 2f)
            val center = Offset(size.width / 2f, size.height / 2f)
            // 半径基准取面短边：辉光半径按短边比例收口，长短边不另起私有档位。
            val short = size.minDimension

            // 外层三段衰减：0f 满辉光 → 0.55f 余 40% → 1f 全透；衰减点位与旧件逐条保留。
            val outer = Brush.radialGradient(
                0f to base.copy(alpha = base.alpha * MaterialTokens.GLOW_OUTER_ALPHA * scale),
                0.55f to base.copy(alpha = base.alpha * MaterialTokens.GLOW_OUTER_ALPHA * 0.4f * scale),
                1f to Color.Transparent,
                center = center,
                radius = short * MaterialTokens.GLOW_OUTER_RADIUS,
            )
            // 中层单段淡出：弱金微光，半径 0.66 短边；金底换槽后旧 16% 派生 alpha 在本件保留。
            val midBrush = Brush.radialGradient(
                0f to mid.copy(alpha = mid.alpha * MIST_GOLD_ALPHA * MaterialTokens.GLOW_MID_ALPHA * scale),
                1f to Color.Transparent,
                center = center,
                radius = short * MaterialTokens.GLOW_MID_RADIUS,
            )
            // 内层亮芯：弱金压底，半径 0.34 短边；核心金 alpha 与强度系数逐条取自 MaterialTokens。
            val coreBrush = Brush.radialGradient(
                0f to core.copy(
                    alpha = MaterialTokens.GLOW_CORE_GOLD_ALPHA * MaterialTokens.GLOW_CORE_ALPHA * scale,
                ),
                1f to Color.Transparent,
                center = center,
                radius = short * MaterialTokens.GLOW_CORE_RADIUS,
            )

            // 三层叠层顺序：外 → 中 → 内逐层叠画；叠层数 3 不变，不退化纯色描边。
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

/** 中层弱金微光派生 alpha：旧 EasternTokens.goldGlow 的金 16%，金底换槽后在本件保留，避免中层辉光升档。 */
private const val MIST_GOLD_ALPHA: Float = 0.16f
