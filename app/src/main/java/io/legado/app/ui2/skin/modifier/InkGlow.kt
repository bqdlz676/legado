package io.legado.app.ui2.skin.modifier

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 墨爆辉光：以圆心径向渐变叠 [SkinPalette.glowWarm]（暖）与 [SkinPalette.glowCool]（冷）双色辉光。
 *
 * [intensity] 整体缩放辉光强度（≥0）；取色全部来自当前皮肤色板，组件内不硬编码颜色。
 */
/** 干活的非 @Composable 重载：显式传 [spec]，供跨层装配与测试复用。 */
fun Modifier.inkGlow(
    spec: SkinSpec,
    intensity: Float = 1f,
): Modifier = this.drawWithCache {
    val scale = intensity.coerceAtLeast(0f).coerceAtMost(2f)
    val warm = Color(spec.palette.glowWarm).copy(alpha = alphaOf(spec.palette.glowWarm) * scale)
    val cool = Color(spec.palette.glowCool).copy(alpha = alphaOf(spec.palette.glowCool) * scale)
    onDrawBehind {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension / 2f
        drawRect(
            Brush.radialGradient(
                colors = listOf(warm, cool),
                center = center,
                radius = radius,
            ),
        )
    }
}

/**
 * @Composable 便捷重载：在组合上下文里读 [LocalSkin]，再转交上面的非 Composable 重载。
 */
@Composable
fun Modifier.inkGlow(intensity: Float = 1f): Modifier {
    val spec = LocalSkin.current
    return this.inkGlow(spec, intensity)
}

/** 从 0xAARRGGBB 取 alpha 通道换算成 0f..1f。 */
private fun alphaOf(argb: Long): Float = ((argb ushr 24) and 0xFFL) / 255f

@Preview(showBackground = true, name = "绢帛墨金·暗")
@Composable
private fun SilkInkGoldGlowPreview() {
    SkinProvider(skin = BuiltinSkins.silkInkGold) {
        Box(
            Modifier
                .size(120.dp)
                .background(Color(LocalSkin.current.palette.paperBase))
                .inkGlow(),
        )
    }
}

@Preview(showBackground = true, name = "青瓷夜雨·暗")
@Composable
private fun CeladonNightRainGlowPreview() {
    SkinProvider(skin = BuiltinSkins.celadonNightRain) {
        Box(
            Modifier
                .size(120.dp)
                .background(Color(LocalSkin.current.palette.paperBase))
                .inkGlow(),
        )
    }
}

@Preview(showBackground = true, name = "宣纸素白·亮")
@Composable
private fun RicePaperPureGlowPreview() {
    SkinProvider(skin = BuiltinSkins.ricePaperPure) {
        Box(
            Modifier
                .size(120.dp)
                .background(Color(LocalSkin.current.palette.paperBase))
                .inkGlow(),
        )
    }
}
