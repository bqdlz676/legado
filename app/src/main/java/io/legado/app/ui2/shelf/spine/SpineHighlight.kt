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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 书脊上缘暖金高光线：0.5dp 宽，取 [SkinPalette.gold2]。
 *
 * 亮皮 alpha [LIGHT_ALPHA]（0.55）；暗色皮肤下自动降到 [DARK_ALPHA]（0.35），
 * 避免暗底金线过曝。线色全部来自色板，组件内不硬编码色值。
 */
/** 干活的非 @Composable 重载：显式传 [spec]，供跨层装配与测试复用。 */
fun Modifier.spineHighlight(spec: SkinSpec): Modifier = this.drawBehind {
    val alpha = if (spec.isDark) DARK_ALPHA else LIGHT_ALPHA
    val gold = Color(spec.palette.gold2).copy(alpha = alpha)
    val lineWidth = HIGHLINE_WIDTH.dp.toPx()
    drawRect(
        gold,
        topLeft = Offset(0f, 0f),
        size = Size(size.width, lineWidth),
    )
}

/**
 * @Composable 便捷重载：在组合上下文里读 [LocalSkin]，再转交上面的非 Composable 重载。
 */
@Composable
fun Modifier.spineHighlight(): Modifier {
    val spec = LocalSkin.current
    return this.spineHighlight(spec)
}

private const val HIGHLINE_WIDTH = 0.5f
private const val LIGHT_ALPHA = 0.55f
private const val DARK_ALPHA = 0.35f

@Composable
private fun DemoSpine(skin: SkinSpec) {
    SkinProvider(skin = skin) {
        Box(
            Modifier
                .size(width = 30.dp, height = 120.dp)
                .background(Color(LocalSkin.current.palette.paperRaised))
                .spineHighlight(),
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
private fun SilkInkGoldSpineHighlightPreview() = DemoSpine(BuiltinSkins.silkInkGold)

@Preview(showBackground = true, name = "宣纸素白·亮")
@Composable
private fun RicePaperPureSpineHighlightPreview() = DemoSpine(BuiltinSkins.ricePaperPure)
