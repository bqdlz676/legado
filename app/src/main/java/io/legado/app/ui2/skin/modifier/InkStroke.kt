package io.legado.app.ui2.skin.modifier

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 墨线描边：默认走 [SkinPalette.strokeHairline] 细线；[strong] 为 true 时走 [SkinPalette.strokeStrong] 粗线。
 *
 * 线宽由 [width] 传入，圆角固定 12dp；颜色全部来自当前皮肤色板，不硬编码。
 */
/** 干活的非 @Composable 重载：显式传 [spec]，供跨层装配与测试复用。 */
fun Modifier.inkStroke(
    spec: SkinSpec,
    width: Dp = 1.dp,
    strong: Boolean = false,
): Modifier {
    val color = if (strong) {
        Color(spec.palette.strokeStrong)
    } else {
        Color(spec.palette.strokeHairline)
    }
    return this.border(width, color, RoundedCornerShape(12.dp))
}

/**
 * @Composable 便捷重载：在组合上下文里读 [LocalSkin]，再转交上面的非 Composable 重载。
 */
@Composable
fun Modifier.inkStroke(
    width: Dp = 1.dp,
    strong: Boolean = false,
): Modifier {
    val spec = LocalSkin.current
    return this.inkStroke(spec, width, strong)
}

@Preview(showBackground = true, name = "绢帛墨金·暗")
@Composable
private fun SilkInkGoldStrokePreview() {
    SkinProvider(skin = BuiltinSkins.silkInkGold) {
        Box(
            Modifier
                .size(120.dp)
                .background(Color(LocalSkin.current.palette.paperBase))
                .inkStroke(strong = true),
        )
    }
}

@Preview(showBackground = true, name = "青瓷夜雨·暗")
@Composable
private fun CeladonNightRainStrokePreview() {
    SkinProvider(skin = BuiltinSkins.celadonNightRain) {
        Box(
            Modifier
                .size(120.dp)
                .background(Color(LocalSkin.current.palette.paperBase))
                .inkStroke(),
        )
    }
}

@Preview(showBackground = true, name = "宣纸素白·亮")
@Composable
private fun RicePaperPureStrokePreview() {
    SkinProvider(skin = BuiltinSkins.ricePaperPure) {
        Box(
            Modifier
                .size(120.dp)
                .background(Color(LocalSkin.current.palette.paperBase))
                .inkStroke(),
        )
    }
}
