package io.legado.app.ui2.shelf.spine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 烫金书名压印：金色描边 + 极轻暖辉光外发光。
 *
 * 描边取 [SkinPalette.gold3]，辉光取 [SkinPalette.glowWarm]；[enabled] 为 false 时
 * 只保留描边、关闭发光（降级不空白，书名轮廓仍在）。色值全部来自色板，不硬编码。
 */
/** 干活的非 @Composable 重载：显式传 [spec]，供跨层装配与测试复用。 */
fun Modifier.spineGild(
    spec: SkinSpec,
    enabled: Boolean = true,
): Modifier = this.drawBehind {
    val stroke = Color(spec.palette.gold3)
    val strokeWidth = STROKE_WIDTH.dp.toPx()

    if (enabled) {
        val glow = Color(spec.palette.glowWarm).copy(alpha = GLOW_ALPHA)
        drawRect(
            glow,
            topLeft = Offset(-strokeWidth, -strokeWidth),
            size = Size(size.width + 2 * strokeWidth, size.height + 2 * strokeWidth),
        )
    }

    drawRect(
        stroke,
        topLeft = Offset.Zero,
        size = Size(size.width, size.height),
        style = Stroke(strokeWidth),
    )
}

/**
 * @Composable 便捷重载：在组合上下文里读 [LocalSkin]，再转交上面的非 Composable 重载。
 * 不带 [spec] 的调用点落到本重载；显式传 spec 的调用点落到干活重载。
 */
@Composable
fun Modifier.spineGild(enabled: Boolean = true): Modifier {
    val spec = LocalSkin.current
    return this.spineGild(spec, enabled)
}

private const val STROKE_WIDTH = 0.75f
private const val GLOW_ALPHA = 0.18f

@Composable
private fun DemoSpine(skin: SkinSpec) {
    SkinProvider(skin = skin) {
        Box(
            Modifier
                .size(width = 30.dp, height = 120.dp)
                .background(Color(LocalSkin.current.palette.paperRaised))
                .spineGild(enabled = true),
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
private fun SilkInkGoldSpineGildPreview() = DemoSpine(BuiltinSkins.silkInkGold)

@Preview(showBackground = true, name = "宣纸素白·亮")
@Composable
private fun RicePaperPureSpineGildPreview() = DemoSpine(BuiltinSkins.ricePaperPure)
