package io.legado.app.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 三屏磨砂毛玻璃唯一实现（X51）。
 *
 * 口径：API 31（S）及以上走 [BlurEffect] 层模糊（RenderEffect 高斯），叠绢帛半透底与暖金 1dp 描边；
 * API 26–30 无 RenderEffect，不挂模糊层，保留半透绢帛底兜底——不用半透明纯色冒充磨砂，也不伪造
 * 背景截获式 backdrop blur（RenderEffect 模糊的是图层自身内容，窗口级 backdrop 采样由窗口层统一 mediate）。
 *
 * 适用：发现页 / 详情页 / 设置页的浮层、底栏、对话框。卡片域磨砂走 `ui/card/CardFrost.kt`，
 * 阅读页气泡与半屏背板走 `ui/book/read/ink/InkFrost.kt`，三者半径档位不同，不混用。
 */
object FrostGlass {

    /** 当前系统是否具备层模糊能力（API 31+）；版本判断收口此处，避免各屏写成不同比较式。 */
    fun supportsBlur(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        sdkInt >= Build.VERSION_CODES.S

    /** 三屏统一模糊半径（来自 [EasternTokens.FROST_BLUR_RADIUS_DP]）。 */
    val blurRadius: Dp get() = EasternTokens.FROST_BLUR_RADIUS_DP
}

/**
 * 毛玻璃修饰：圆角裁剪 + 真实层模糊（API 31+）+ 绢帛半透底。
 *
 * @param shape 面板圆角。
 * @param radius 模糊半径，默认三屏统一档；变体不得另传私有值，真要分档先在 [EasternTokens] 立档。
 * @param enabled 低端机传 false 不挂模糊层，底色由半透绢帛保底，保帧预算。
 */
fun Modifier.frostGlass(
    shape: Shape,
    radius: Dp = FrostGlass.blurRadius,
    enabled: Boolean = true,
): Modifier = this
    .clip(shape)
    .then(
        if (enabled && FrostGlass.supportsBlur()) {
            Modifier.graphicsLayer {
                val px = radius.toPx()
                renderEffect = BlurEffect(
                    radiusX = px,
                    radiusY = px,
                    edgeTreatment = TileMode.Clamp,
                )
            }
        } else {
            Modifier
        },
    )
    .background(EasternTokens.paperFrost, shape)

/**
 * 磨砂面板盒：圆角 + 真实模糊 + 暖金描边，内容槽置于模糊层之上。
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
            .frostGlass(shape = shape, enabled = enabled)
            .border(1.dp, EasternTokens.goldStroke, shape),
    ) {
        content()
    }
}
