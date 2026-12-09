package io.legado.app.ui2.page.render

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 折线软阴影：沿折角一侧铺一层由墨色淡出的横向渐变，深度越大阴影越暗。
 *
 * @param depth 阴影深度 0f..1f；越界夹取。alpha = 0.10 + 0.25·depth，封顶 0.35，
 *   最深也不把内容压成黑块；depth 为 0 时渐变全透，不产生可见绘制负担。
 * 颜色取 `palette.ink1`，不硬编码。
 * 非组合重载直接接收皮肤规格；组合包装从 [LocalSkin] 取当前皮肤后转调。
 */
fun Modifier.pageShadow(
    spec: SkinSpec,
    depth: Float = 0f,
): Modifier = this.drawWithCache {
    val d = depth.coerceIn(0f, 1f)
    val ink = Color(spec.palette.ink1)
    val alpha = (0.10f + 0.25f * d).coerceAtMost(0.35f)
    val brush = Brush.horizontalGradient(
        colors = listOf(ink.copy(alpha = alpha), Color.Transparent),
    )
    onDrawBehind {
        drawRect(brush)
    }
}

/** 组合包装：读取当前皮肤 [LocalSkin]，转调非组合 [Modifier.pageShadow] 重载。 */
@Composable
fun Modifier.pageShadow(depth: Float = 0f): Modifier {
    val spec = LocalSkin.current
    return this.pageShadow(spec, depth)
}
