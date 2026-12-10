package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawRect
import kotlin.math.max
import kotlin.math.min

/**
 * 选区 / 高亮绘制覆盖层（Compose 手势与绘制层）。
 *
 * 纯裁决在 [InkSelectionCore] / [InkHighlightRenderCore]；本层只负责把渲染带与
 * 选区手柄落到画布：
 *  - 已有高亮带：按首尾字位框并集画底色矩形（填充形 / 下划线 / 波浪 / 删除线 /
 *    框 / 着重号等装饰线由 View 层对照旧 `HighlightDraw` 通道绘制，本层不重复实现）；
 *  - 当前选区：起 / 终点手柄锚点框。
 *
 * 字位矩形由页面视图经 [anchorRect] 回算：偏移 → 字形方框；留白 / 页外返回 null，
 * 覆盖层不落空框（对照旧 `touchRough` 落空口径，`ContentTextView.kt:802-857`）。
 */
@Composable
fun InkSelectionOverlay(
    draft: InkSelectionDraft?,
    bands: List<InkHighlightRenderCore.InkRenderBand>,
    anchorRect: (offset: Int) -> Rect?,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        bands.forEach { band ->
            val start = anchorRect(band.startOffset) ?: return@forEach
            val end = anchorRect(band.endOffset - 1) ?: return@forEach
            val rect = Rect(
                left = minOf(start.left, end.left),
                top = minOf(start.top, end.top),
                right = maxOf(start.right, end.right),
                bottom = maxOf(start.bottom, end.bottom),
            )
            drawRect(
                color = bandFill(band.style.fill),
                topLeft = rect.topLeft,
                size = rect.size,
            )
        }
        if (draft != null) {
            anchorRect(draft.start.offset)?.let { handle ->
                drawHandle(handle)
            }
            anchorRect(draft.end.offset)?.let { handle ->
                drawHandle(handle)
            }
        }
    }
}

/** 填充色：样式填充非零用填充色；零 = 无底色（装饰线通道承担，旧 `HighlightStyle.isEmpty`）。 */
private fun bandFill(fill: Int): Color =
    if (fill != 0) Color(fill) else Color.Transparent

/** 手柄锚点框：起终点共用字位框；手柄收口由 View 层光标图标通道绘制。 */
private fun androidx.compose.ui.graphics.DrawScope.drawHandle(anchor: Rect) {
    drawRect(
        color = InkTokens.textAccent.copy(alpha = 0.55f),
        topLeft = anchor.topLeft,
        size = anchor.size,
    )
}
