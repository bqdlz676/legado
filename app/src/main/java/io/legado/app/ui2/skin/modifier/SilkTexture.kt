package io.legado.app.ui2.skin.modifier

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 绢帛经纬纹理：画横竖细线，密度取 [SkinMaterial.silkWeaveDensity]，透明度取 [SkinMaterial.silkOpacity]。
 *
 * 降级策略：密度 >0.8 时线距翻倍保帧率（低端机减线条密度，不删纹理本身）；
 * 密度为 0 时不画线；透明度为 0 时线全透，不产生可见绘制负担。
 */
/** 干活的非 @Composable 重载：显式传 [spec]，供跨层装配与测试复用。 */
fun Modifier.silkTexture(spec: SkinSpec): Modifier = this.drawWithCache {
    val density = spec.material.silkWeaveDensity.coerceIn(0f, 1f)
    val opacity = spec.material.silkOpacity.coerceIn(0f, 1f)
    val spacing = if (density > 0.8f) {
        2f / density.coerceAtLeast(0.01f)
    } else {
        1f / density.coerceAtLeast(0.01f)
    }
    val lineColor = Color(spec.palette.gold1).copy(alpha = opacity)
    onDrawBehind {
        if (density <= 0f) return@onDrawBehind
        var x = 0f
        while (x < size.width) {
            drawLine(
                color = lineColor,
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = 1f,
            )
            x += spacing
        }
        var y = 0f
        while (y < size.height) {
            drawLine(
                color = lineColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1f,
            )
            y += spacing
        }
    }
}

/**
 * @Composable 便捷重载：在组合上下文里读 [LocalSkin]，再转交上面的非 Composable 重载。
 */
@Composable
fun Modifier.silkTexture(): Modifier {
    val spec = LocalSkin.current
    return this.silkTexture(spec)
}

@Preview(showBackground = true, name = "绢帛墨金·暗")
@Composable
private fun SilkInkGoldSilkPreview() {
    SkinProvider(skin = BuiltinSkins.silkInkGold) {
        Box(
            Modifier
                .size(120.dp)
                .background(Color(LocalSkin.current.palette.paperBase))
                .silkTexture(),
        )
    }
}

@Preview(showBackground = true, name = "青瓷夜雨·暗")
@Composable
private fun CeladonNightRainSilkPreview() {
    SkinProvider(skin = BuiltinSkins.celadonNightRain) {
        Box(
            Modifier
                .size(120.dp)
                .background(Color(LocalSkin.current.palette.paperBase))
                .silkTexture(),
        )
    }
}

@Preview(showBackground = true, name = "宣纸素白·亮")
@Composable
private fun RicePaperPureSilkPreview() {
    SkinProvider(skin = BuiltinSkins.ricePaperPure) {
        Box(
            Modifier
                .size(120.dp)
                .background(Color(LocalSkin.current.palette.paperBase))
                .silkTexture(),
        )
    }
}
