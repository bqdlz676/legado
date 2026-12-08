package io.legado.app.ui2.skin.compose

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 皮肤提供层：包在界面树根上，把 [skin] 注入 [LocalSkin]。
 * 切换走 Crossfade(tween 250ms)；[SkinMotion.reduced] 或 [animate] 为 false 时时长归 0，瞬时切换。
 */
@Composable
fun SkinProvider(
    skin: SkinSpec,
    animate: Boolean = true,
    content: @Composable () -> Unit,
) {
    val durationMillis = if (skin.motion.reduced || !animate) 0 else 250
    Crossfade(
        targetState = skin,
        animationSpec = tween(durationMillis = durationMillis),
        label = "skin-switch",
    ) { current ->
        CompositionLocalProvider(LocalSkin provides current) {
            content()
        }
    }
}

@Preview(showBackground = true, name = "绢帛墨金·暗")
@Composable
private fun SilkInkGoldPreview() {
    SkinProvider(skin = BuiltinSkins.silkInkGold) {
        DemoPane()
    }
}

@Preview(showBackground = true, name = "青瓷夜雨·暗")
@Composable
private fun CeladonNightRainPreview() {
    SkinProvider(skin = BuiltinSkins.celadonNightRain) {
        DemoPane()
    }
}

@Preview(showBackground = true, name = "宣纸素白·亮")
@Composable
private fun RicePaperPurePreview() {
    SkinProvider(skin = BuiltinSkins.ricePaperPure) {
        DemoPane()
    }
}

@Composable
private fun DemoPane() {
    // 同 spine 三件：BasicText 的 color 形参是 ColorProducer（普通 lambda），
    // LocalSkin.current 只能在组合作用域求值，故先取色再让 lambda 捕获。
    val paperColor = Color(LocalSkin.current.palette.paperBase)
    val textColor = Color(LocalSkin.current.palette.textPrimary)
    val skinName = LocalSkin.current.name
    Box(Modifier.background(paperColor)) {
        BasicText(
            text = skinName,
            color = { textColor },
        )
    }
}
