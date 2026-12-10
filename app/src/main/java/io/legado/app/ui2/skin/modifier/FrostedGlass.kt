package io.legado.app.ui2.skin.modifier

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 磨砂毛玻璃：模糊层 + [SkinPalette.scrim] 遮罩叠层，圆角取 [cornerRadius]。
 *
 * 降级策略：[SkinMaterial.blurEnabled] 为 false 时退化为纯 scrim 叠层（不删叠层、不留空白）；
 * 模糊半径取 [SkinMaterial.blurRadius]，负值夹到 0。
 */
/** 干活的非 @Composable 重载：显式传 [spec]，供跨层装配与测试复用。 */
fun Modifier.frostedGlass(
    spec: SkinSpec,
    cornerRadius: Dp = 16.dp,
): Modifier {
    val blurred = if (spec.material.blurEnabled) {
        this.blur(spec.material.blurRadius.coerceAtLeast(0f).dp)
    } else {
        this
    }
    return blurred
        .clip(RoundedCornerShape(cornerRadius))
        .background(Color(spec.palette.scrim))
}

/**
 * @Composable 便捷重载：在组合上下文里读 [LocalSkin]，再转交上面的非 Composable 重载。
 */
@Composable
fun Modifier.frostedGlass(cornerRadius: Dp = 16.dp): Modifier {
    val spec = LocalSkin.current
    return this.frostedGlass(spec, cornerRadius)
}

@Preview(showBackground = true, name = "绢帛墨金·暗")
@Composable
private fun SilkInkGoldFrostPreview() {
    SkinProvider(skin = BuiltinSkins.silkInkGold) {
        Box(
            Modifier
                .size(120.dp)
                .background(Color(LocalSkin.current.palette.paperBase))
                .frostedGlass(),
        )
    }
}

@Preview(showBackground = true, name = "青瓷夜雨·暗")
@Composable
private fun CeladonNightRainFrostPreview() {
    SkinProvider(skin = BuiltinSkins.celadonNightRain) {
        Box(
            Modifier
                .size(120.dp)
                .background(Color(LocalSkin.current.palette.paperBase))
                .frostedGlass(),
        )
    }
}

@Preview(showBackground = true, name = "宣纸素白·亮")
@Composable
private fun RicePaperPureFrostPreview() {
    SkinProvider(skin = BuiltinSkins.ricePaperPure) {
        Box(
            Modifier
                .size(120.dp)
                .background(Color(LocalSkin.current.palette.paperBase))
                .frostedGlass(),
        )
    }
}
