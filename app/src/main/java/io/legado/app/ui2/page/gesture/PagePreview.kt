package io.legado.app.ui2.page.gesture

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.page.curl.Corner
import io.legado.app.ui2.page.curl.CurlGeometry
import io.legado.app.ui2.page.render.PageCurlCanvas
import io.legado.app.ui2.page.render.foldHighlight
import io.legado.app.ui2.page.render.pageShadow
import io.legado.app.ui2.page.render.pageTexture
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.spec.BuiltinSkins

/** 预览用静态折角：右上角卷起一半弧度，三套皮肤同框对照。 */
private val previewCurl = CurlGeometry(
    corner = Corner.TopRight,
    anchorX = 320f,
    anchorY = 0f,
    radius = 90f,
    angle = CurlGeometry.MAX_ANGLE * 0.5f,
)

@Composable
private fun PageStage() {
    val spec = LocalSkin.current
    Box(
        Modifier
            .size(160.dp)
            .background(Color(spec.palette.paperBase))
            .pageTexture()
            .pageShadow(depth = 0.5f)
            .foldHighlight(),
    ) {
        // PageCurlCanvas 的形参序为 (curl, content, modifier)，content 须具名传入，
        // 尾缀 lambda 会被编译器误配到末位 modifier 槽；颜色走 TextStyle，对齐 1.12 签名。
        PageCurlCanvas(
            curl = previewCurl,
            content = {
                BasicText(
                    text = spec.name,
                    style = TextStyle(color = Color(spec.palette.textPrimary)),
                )
            },
        )
    }
}

@Preview(showBackground = true, name = "绢帛墨金·暗")
@Composable
private fun SilkInkGoldPagePreview() {
    SkinProvider(skin = BuiltinSkins.silkInkGold) { PageStage() }
}

@Preview(showBackground = true, name = "青瓷夜雨·暗")
@Composable
private fun CeladonNightRainPagePreview() {
    SkinProvider(skin = BuiltinSkins.celadonNightRain) { PageStage() }
}

@Preview(showBackground = true, name = "宣纸素白·亮")
@Composable
private fun RicePaperPurePagePreview() {
    SkinProvider(skin = BuiltinSkins.ricePaperPure) { PageStage() }
}
