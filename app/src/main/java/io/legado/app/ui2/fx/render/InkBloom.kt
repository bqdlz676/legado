package io.legado.app.ui2.fx.render

import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 墨点外扩光晕：两层径向渐变叠加——外层大范围淡晕，内层近心亮晕。
 *
 * 颜色取 `LocalSkin.current.palette.glowWarm`，经 [intensity] 整体缩放强度；组件内不硬编码颜色。
 * 强度夹到 0f..2f；0f 时光晕全透，不产生可见绘制负担。
 */
@Composable
fun Modifier.inkBloom(
    spec: SkinSpec = LocalSkin.current,
    intensity: Float = 1f,
): Modifier = this.drawWithCache {
    val scale = intensity.coerceAtLeast(0f).coerceAtMost(2f)
    val warm = Color(spec.palette.glowWarm)
    onDrawBehind {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerRadius = size.minDimension / 2f
        // 外层：大范围低透明度弥散。
        drawRect(
            Brush.radialGradient(
                colors = listOf(warm.copy(alpha = warm.alpha * 0.25f * scale), Color.Transparent),
                center = center,
                radius = outerRadius,
            ),
        )
        // 内层：近心收紧的亮晕。
        drawRect(
            Brush.radialGradient(
                colors = listOf(warm.copy(alpha = warm.alpha * 0.6f * scale), Color.Transparent),
                center = center,
                radius = outerRadius * 0.55f,
            ),
        )
    }
}
