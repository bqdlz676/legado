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
import io.legado.app.help.config.AppConfig
import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 皮肤提供层：包在界面树根上，把 [skin] 注入 [LocalSkin]。
 * 切换走 Crossfade(tween 250ms)；[SkinMotion.reduced] 或 [animate] 为 false 时时长归 0，瞬时切换。
 *
 * 〔黑白灰配色接线〕墨水屏开关 `AppConfig.enableMangaGray` 打开时，在本出口处把色板统一
 * 灰度化（`SkinSpec.grayed()` → `SkinGrayFilter` Rec.709 亮度映射）再注入 [LocalSkin]。
 * 这里是色板抵达消费组件前的
 * 唯一收口：全站组件一律经 `LocalSkin.current` 取色，不需要在每个使用点各判一次开关；
 * 注册表 / 内置皮肤保留原色，供切换圆点与预览展示真实肤色。
 */
@Composable
fun SkinProvider(
    skin: SkinSpec,
    animate: Boolean = true,
    content: @Composable () -> Unit,
) {
    val effectiveSkin = if (AppConfig.enableMangaGray) skin.grayed() else skin
    val durationMillis = if (effectiveSkin.motion.reduced || !animate) 0 else 250
    Crossfade(
        targetState = effectiveSkin,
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
    val textColor = Color(LocalSkin.current.palette.textPrimary)
    Box(Modifier.background(Color(LocalSkin.current.palette.paperBase))) {
        BasicText(
            text = LocalSkin.current.name,
            color = { textColor },
        )
    }
}
