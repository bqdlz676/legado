package io.legado.app.ui2.page.render

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 纸面细噪点：按确定性 hash 撒细点，强度取 `material.paperGrain`。
 *
 * - grain 为 0 时不画任何点；
 * - 降级：低端机预算开关 `motion.blurBudgetLowEnd` 为 false 时噪点密度减半（步长翻倍），
 *   只降密度、不删纹理本身；
 * - 点色取 `palette.ink3`，透明度随 grain 缩放，不硬编码色值。
 * 非组合重载直接接收皮肤规格；组合包装从 [LocalSkin] 取当前皮肤后转调。
 */
fun Modifier.pageTexture(spec: SkinSpec): Modifier = this.drawWithCache {
    val grain = spec.material.paperGrain.coerceIn(0f, 1f)
    // 规格约定：低端机预算开关为 false 时降低噪点密度，保帧率但保留纸面颗粒。
    val halveDensity = !spec.motion.blurBudgetLowEnd
    val baseStep = 16f / grain.coerceAtLeast(0.05f)
    val step = if (halveDensity) baseStep * 2f else baseStep
    val dotColor = Color(spec.palette.ink3).copy(alpha = 0.12f * grain)

    onDrawBehind {
        if (grain <= 0f) return@onDrawBehind
        var row = 0
        var y = step / 2f
        while (y < size.height) {
            var col = 0
            var x = step / 2f
            while (x < size.width) {
                if (hash01(row, col) > 0.5f) {
                    drawCircle(dotColor, radius = 0.8f, center = Offset(x, y))
                }
                x += step
                col++
            }
            y += step
            row++
        }
    }
}

/** 组合包装：读取当前皮肤 [LocalSkin]，转调非组合 [Modifier.pageTexture] 重载。 */
@Composable
fun Modifier.pageTexture(): Modifier {
    val spec = LocalSkin.current
    return this.pageTexture(spec)
}

/** 行/列确定性散列到 0f..1f，禁 Random，保证同格同点可复现。 */
private fun hash01(row: Int, col: Int): Float {
    var h = row * 374761393 + col * 668265263
    h = h xor (h shr 13)
    h *= 1274126177
    h = h xor (h shr 16)
    return (h and 0x7FFFFFFF) / 2147483647f
}
