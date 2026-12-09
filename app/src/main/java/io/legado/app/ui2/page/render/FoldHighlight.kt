package io.legado.app.ui2.page.render

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 折角边缘高光：沿页面上缘画 1dp 描金线，取 `palette.gold2`。
 *
 * 亮皮 alpha 0.40；暗皮金底偏沉，高光压到 0.28 避免反光刺眼。颜色不硬编码。
 * 非组合重载直接接收皮肤规格；组合包装从 [LocalSkin] 取当前皮肤后转调。
 */
fun Modifier.foldHighlight(spec: SkinSpec): Modifier = this.drawWithCache {
    val alpha = if (spec.isDark) 0.28f else 0.4f
    val gold = Color(spec.palette.gold2).copy(alpha = alpha)
    val stroke = 1.dp.toPx()
    onDrawBehind {
        drawLine(
            color = gold,
            start = Offset(0f, 0f),
            end = Offset(size.width, 0f),
            strokeWidth = stroke,
        )
    }
}

/** 组合包装：读取当前皮肤 [LocalSkin]，转调非组合 [Modifier.foldHighlight] 重载。 */
@Composable
fun Modifier.foldHighlight(): Modifier {
    val spec = LocalSkin.current
    return this.foldHighlight(spec)
}
