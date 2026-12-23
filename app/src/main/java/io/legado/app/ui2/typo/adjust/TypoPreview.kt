package io.legado.app.ui2.typo.adjust

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.typo.metric.TypeKind
import io.legado.app.ui2.typo.render.AnnotationText
import io.legado.app.ui2.typo.render.BodyText
import io.legado.app.ui2.typo.render.DropCap
import io.legado.app.ui2.typo.render.RubyText

/**
 * 排印预览：三套皮肤各一版（标题 / 正文 / 首字下沉 / 注音 / 夹批 / 题注 / 眉批），
 * 另出一版调节控件预览；颜色全部走 `LocalSkin.current.palette`。
 */
@Composable
private fun TypoSheet() {
    val spec = LocalSkin.current
    Column(
        Modifier
            .background(Color(spec.palette.paperBase))
            .padding(16.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
    ) {
        BodyText("临江仙·夜归临皋", kind = TypeKind.Title)
        DropCap('夜')
        BodyText("夜饮东坡醒复醉，归来仿佛三更。家童鼻息已雷鸣。敲门都不应，倚杖听江声。")
        RubyText(base = "山", ruby = "shān")
        AnnotationText("夹批：此句心境旷达。\n下一批：用字宜细辨。")
        BodyText("题注：录自东坡乐府卷二", kind = TypeKind.Caption)
        BodyText("眉批小字随文附注", kind = TypeKind.Rubric)
    }
}

@Preview(showBackground = true, name = "绢帛墨金·排印")
@Composable
private fun SilkInkGoldTypoPreview() {
    SkinProvider(skin = BuiltinSkins.silkInkGold) { TypoSheet() }
}

@Preview(showBackground = true, name = "青瓷夜雨·排印")
@Composable
private fun CeladonNightRainTypoPreview() {
    SkinProvider(skin = BuiltinSkins.celadonNightRain) { TypoSheet() }
}

@Preview(showBackground = true, name = "宣纸素白·排印")
@Composable
private fun RicePaperPureTypoPreview() {
    SkinProvider(skin = BuiltinSkins.ricePaperPure) { TypoSheet() }
}

@Preview(showBackground = true, name = "调节控件")
@Composable
private fun ControlsPreview() {
    SkinProvider(skin = BuiltinSkins.silkInkGold) {
        var scale by remember { mutableStateOf(1.0f) }
        var justified by remember { mutableStateOf(true) }
        Column(Modifier.padding(16.dp)) {
            TypeAdjuster(scale = scale, onScale = { scale = it })
            JustifyToggle(justified = justified, onToggle = { justified = it })
        }
    }
}
