package io.legado.app.ui2.shelf.spine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 书脊双层斜投影：软阴影（远一层、低 alpha、偏移大）+ 接触阴影（贴底、偏移小）。
 *
 * 墨色取自色板 ink 阶：软阴影 ink2，接触阴影 ink1；两层 alpha 均不超过 [CONTACT_ALPHA]（0.28）。
 * 光源方向由 [lightFromLeft] 决定，斜切系数与 [SpineGeometry.shadowSkew] 对称口径一致。
 */
/** 干活的非 @Composable 重载：显式传 [spec]，供跨层装配与测试复用。 */
fun Modifier.spineShadow(
    spec: SkinSpec,
    lightFromLeft: Boolean = true,
): Modifier = this.drawBehind {
    val softInk = Color(spec.palette.ink2)
    val contactInk = Color(spec.palette.ink1)
    val skew = SpineGeometry(size.width.toDp(), size.height.toDp(), 0.dp)
        .shadowSkew(lightFromLeft)

    // 软阴影：远景一层，偏移与圆角更大，alpha 较低
    val softOffset = Offset(skew * size.width * 0.15f, size.height * 0.06f)
    drawRoundRect(
        color = softInk.copy(alpha = SOFT_ALPHA),
        topLeft = softOffset,
        size = Size(size.width, size.height),
        cornerRadius = CornerRadius(6.dp.toPx()),
    )

    // 接触阴影：贴身一层，偏移小，alpha 封顶 0.28
    val contactOffset = Offset(skew * size.width * 0.05f, size.height * 0.02f)
    drawRoundRect(
        color = contactInk.copy(alpha = CONTACT_ALPHA),
        topLeft = contactOffset,
        size = Size(size.width, size.height),
        cornerRadius = CornerRadius(3.dp.toPx()),
    )
}

/**
 * @Composable 便捷重载：在组合上下文里读 [LocalSkin]，再转交上面的非 Composable 重载。
 */
@Composable
fun Modifier.spineShadow(lightFromLeft: Boolean = true): Modifier {
    val spec = LocalSkin.current
    return this.spineShadow(spec, lightFromLeft)
}

private const val SOFT_ALPHA = 0.16f
private const val CONTACT_ALPHA = 0.28f

@Composable
private fun DemoSpine(skin: SkinSpec) {
    SkinProvider(skin = skin) {
        Box(
            Modifier
                .size(width = 30.dp, height = 120.dp)
                .background(Color(LocalSkin.current.palette.paperRaised))
                .spineShadow(lightFromLeft = true),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "书名",
                style = TextStyle(color = Color(LocalSkin.current.palette.textPrimary)),
            )
        }
    }
}

@Preview(showBackground = true, name = "绢帛墨金·暗")
@Composable
private fun SilkInkGoldSpineShadowPreview() = DemoSpine(BuiltinSkins.silkInkGold)

@Preview(showBackground = true, name = "宣纸素白·亮")
@Composable
private fun RicePaperPureSpineShadowPreview() = DemoSpine(BuiltinSkins.ricePaperPure)
