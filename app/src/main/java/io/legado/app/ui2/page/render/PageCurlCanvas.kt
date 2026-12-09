package io.legado.app.ui2.page.render

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import io.legado.app.help.config.AppConfig
import io.legado.app.ui2.page.curl.backfaceAlpha
import io.legado.app.ui2.page.curl.Corner
import io.legado.app.ui2.page.curl.CurlGeometry
import io.legado.app.ui2.skin.compose.LocalSkin
import kotlin.math.PI

/**
 * 翻页曲面画布：把 [content] 包在一层可透视折角的容器里。
 *
 * - [graphicsLayer] 按折角弧度做 rotationY / rotationX 透视倾斜，配 cameraDistance 出 3D 翻卷感；
 * - [drawWithCache] 在内容背后叠一层纸背阴影，透明度随折角进度走 [backfaceAlpha]，
 *   暗皮封顶 0.40、亮皮封顶 0.55，最卷时纸背仍可读，不许全黑。
 * - [curl] 为 null 时不倾斜、不叠阴影，即平页。
 * 颜色全部取自 `LocalSkin.current.palette`，组件内不硬编码色值。
 *
 * R14 关 3D（[AppConfig.no3D]）：退化为平面切换——角度归零、不配透视相机距离、
 * 不叠纸背阴影；[content] 照常渲染，翻页手势与翻页链路不受影响。
 */
@Composable
fun PageCurlCanvas(
    curl: CurlGeometry?,
    content: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val threeDDisabled = AppConfig.no3D
    val degrees = if (threeDDisabled || curl == null) 0f else curl.angle * 180f / PI.toFloat()
    val (rotationX, rotationY) = if (threeDDisabled) {
        0f to 0f
    } else when (curl?.corner) {
        Corner.TopLeft -> 0f to -degrees
        Corner.TopRight -> 0f to degrees
        Corner.BottomLeft -> degrees to 0f
        Corner.BottomRight -> -degrees to 0f
        null -> 0f to 0f
    }

    Box(
        modifier
            .graphicsLayer {
                this.rotationX = rotationX
                this.rotationY = rotationY
                if (!threeDDisabled) cameraDistance = 12.dp.toPx()
            }
            .drawWithCache {
                val backface = if (!threeDDisabled && curl != null) {
                    val foldT = (curl.angle / CurlGeometry.MAX_ANGLE).coerceIn(0f, 1f)
                    Color(spec.palette.paperSunken).copy(
                        alpha = backfaceAlpha(foldT, spec.isDark),
                    )
                } else {
                    Color.Transparent
                }
                onDrawBehind {
                    if (!threeDDisabled && curl != null) drawRect(backface)
                }
            },
    ) {
        content()
    }
}
