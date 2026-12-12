package io.legado.app.ui.components.material

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.EasternTokens

/**
 * 磨砂毛玻璃材质（三屏 / 卡片 / 阅读页气泡之外的公共悬浮面统一入口）。
 *
 * 三层口径：
 *  1. 真模糊：API 31（S）及以上挂 [Modifier.blur] 高斯层模糊；旧版本 / 低端档位不挂模糊层，
 *     由分层半透底色 + 种子颗粒叠层兜底，不用一块不透明纯色冒充磨砂。
 *  2. 分层底色：绢帛半透底（[EasternTokens.paperFrost]）+ 暖金暖染 + 顶部受光渐变，三层
 *     半透叠加，避免单层平涂的塑料感。
 *  3. 颗粒：[PaperGrain] 种子化噪点叠层，雾面质感。
 *
 * 边界说明（不伪造 backdrop blur）：Android RenderEffect / `Modifier.blur` 模糊的是图层自身
 * 内容，并不截取背后背景做窗口级 backdrop 采样；真正的背景截获模糊需窗口层统一 mediate。
 * 本件不伪造背后采样，视觉上靠半透分层 + 颗粒达成磨砂观感。
 *
 * 快照降级：Paparazzi / layoutlib 静态渲染不执行 RenderEffect 高斯模糊，帧内模糊层不生效；
 * 此时分层半透底色 + 颗粒等效方案仍在，磨砂观感在帧内成立（见回执「帧说明」）。
 */
object FrostMaterial {

    /** 当前系统是否具备层模糊能力（API 31+）；版本判断收口此处，避免各屏写成不同比较式。 */
    fun supportsBlur(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        sdkInt >= Build.VERSION_CODES.S

    /** 三屏统一模糊半径（来自 [EasternTokens.FROST_BLUR_RADIUS_DP]）。 */
    val blurRadius: Dp get() = EasternTokens.FROST_BLUR_RADIUS_DP
}

/**
 * 磨砂分层底色：绢帛半透底 + 暖金暖染 + 顶部受光渐变；不含模糊层与颗粒，供修饰链拼装。
 */
private fun Modifier.frostBase(shape: Shape): Modifier = this
    .background(EasternTokens.paperFrost, shape)
    .background(EasternTokens.gold.copy(alpha = MaterialTokens.FROST_WASH_ALPHA), shape)
    .background(
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = MaterialTokens.FROST_SHEEN_ALPHA),
                Color.Transparent,
            ),
        ),
        shape,
    )

/**
 * 磨砂修饰链：圆角裁剪 + 真高斯模糊（API 31+）+ 分层底色。
 *
 * @param shape 面板圆角。
 * @param radius 模糊半径，默认三屏统一档；变体不得另传私有值，真要分档先在 [EasternTokens] 立档。
 * @param enabled 低端机传 false 不挂模糊层，底色由分层半透 + 颗粒保底，保帧预算。
 */
fun Modifier.frostMaterial(
    shape: Shape,
    radius: Dp = FrostMaterial.blurRadius,
    enabled: Boolean = true,
): Modifier = this
    .clip(shape)
    .then(
        if (enabled && FrostMaterial.supportsBlur()) {
            Modifier.blur(radius = radius, edgeTreatment = BlurredEdgeTreatment.Unbounded)
        } else {
            Modifier
        },
    )
    .frostBase(shape)

/**
 * 磨砂面板盒：圆角 + 真模糊 + 分层底色 + 颗粒 + 暖金描边，内容槽置于材质层之上。
 *
 * 形参只有配置（modifier / shape / enabled）与内容槽，不带交互回调。
 *
 * @param shape 面板圆角，默认组件库 sheet 圆角。
 * @param enabled 是否挂模糊层（低端机可关）。
 */
@Composable
fun FrostPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(ComponentTokens.sheetRadius),
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .frostMaterial(shape = shape, enabled = enabled)
            .paperGrain(alpha = MaterialTokens.FROST_GRAIN_ALPHA)
            .border(1.dp, EasternTokens.goldStroke, shape),
    ) {
        content()
    }
}
