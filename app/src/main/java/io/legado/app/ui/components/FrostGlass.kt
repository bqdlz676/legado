package io.legado.app.ui.components

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import io.legado.app.ui.components.material.FrostMaterial
import io.legado.app.ui.components.material.frostMaterial

/**
 * 三屏磨砂毛玻璃旧入口（X51）。
 *
 * 〔收口〕实现已收拢到 `ui/components/material/FrostMaterial.kt`：本件只保留旧公开符号做委托，
 * 调用侧（发现页卡片、对话框骨架、半屏背板、详情页浮层）签名不变；新磨砂面直接用
 * [io.legado.app.ui.components.material.FrostPanel] / [io.legado.app.ui.components.material.frostMaterial]。
 * 需要背景副本被真高斯柔化的背板场景，用
 * [io.legado.app.ui.components.material.BackdropFrostPanel]（显式 backdrop 槽）。
 *
 * 边界同材质件：RenderEffect / `Modifier.blur` 模糊图层自身内容，不读取面板之外兄弟层背板像素；
 * Android 公共 API 无按视图 backdrop 采样通道，窗口级模糊只作用于整窗后方。API 26–30 与低端
 * 档位由分层半透底色 + 种子颗粒兜底，不用半透明纯色冒充磨砂。
 */
object FrostGlass {

    /** 当前系统是否具备层模糊能力（API 31+）；版本判断收口材质件。 */
    fun supportsBlur(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        FrostMaterial.supportsBlur(sdkInt)

    /** 三屏统一模糊半径（来自材质件）。 */
    // 上游是 @Composable getter（读 CompositionLocal），委托处必须同样标 @Composable。
    val blurRadius: Dp @Composable get() = FrostMaterial.blurRadius
}

/**
 * 磨砂修饰：圆角裁剪 + 真高斯模糊（API 31+）+ 分层底色，委托材质件。
 *
 * @param shape 面板圆角。
 * @param radius 模糊半径，默认三屏统一档。
 * @param enabled 低端机传 false 不挂模糊层，底色由分层半透保底。
 */
@Composable
fun Modifier.frostGlass(
    shape: Shape,
    radius: Dp = FrostGlass.blurRadius,
    enabled: Boolean = true,
): Modifier = this.frostMaterial(shape = shape, radius = radius, enabled = enabled)

/**
 * 磨砂面板盒：委托 [io.legado.app.ui.components.material.FrostPanel]。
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
    io.legado.app.ui.components.material.FrostPanel(
        modifier = modifier,
        shape = shape,
        enabled = enabled,
        content = content,
    )
}
