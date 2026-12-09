package io.legado.app.ui2.fx.render

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 墨点外扩光晕：两层径向渐变叠加——外层大范围淡晕，内层近心亮晕。
 *
 * 颜色取 [SkinSpec.palette.glowWarm]，经 [intensity] 整体缩放强度；组件内不硬编码颜色。
 * 强度夹到 0f..2f；0f 时光晕全透，不产生可见绘制负担。
 *
 * 非组合重载直接接收皮肤规格，供非组合绘制链路复用；组合包装从 [LocalSkin] 取当前皮肤后转调。
 */
fun Modifier.inkBloom(
    spec: SkinSpec,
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

/** 组合包装：读取当前皮肤 [LocalSkin]，转调非组合 [Modifier.inkBloom] 重载。 */
@Composable
fun Modifier.inkBloom(intensity: Float = 1f): Modifier {
    val spec = LocalSkin.current
    return this.inkBloom(spec, intensity)
}
