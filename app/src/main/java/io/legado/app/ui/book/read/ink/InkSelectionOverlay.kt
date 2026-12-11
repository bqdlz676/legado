package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * 选区 / 高亮绘制覆盖层（Compose 手势与绘制层）。
 *
 * 纯裁决在 [InkSelectionCore] / [InkHighlightRenderCore]；本层只负责落笔：
 *  - 已有高亮带：**逐行**取字框并集（[rectsFor]），行缝与短行留白不再被填满
 *    （旧实现取首末字框并集，多行必糊成一整块，见桶内《观感复检.md》P0-1）；
 *  - 当前选区：中段叠极低透明度底色（让「选中面」看得见），两端手柄格保持高对比；
 *  - 装饰线（下划线 / 波浪 / 删除线 / 框 / 着重号）由 View 层旧 `HighlightDraw` 通道承担，
 *    本层不重复实现（与基线注释口径一致）。
 *
 * @param rectsFor 正文区间 → 逐行字框（`[start, endExclusive)`，空表=无可画）。
 * @param anchorRect 单字位框（手柄定位用）；留白 / 页外返回 null，不落空框。
 */
@Composable
fun InkSelectionOverlay(
    draft: InkSelectionDraft?,
    bands: List<InkHighlightRenderCore.InkRenderBand>,
    rectsFor: (start: Int, endExclusive: Int) -> List<Rect>,
    anchorRect: (offset: Int) -> Rect?,
    tone: PageTone = PageTone.LIGHT,
    candlelight: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        bands.forEach { band ->
            val fill = bandFill(band.style.fill, tone, candlelight)
            // 逐行落笔：底色按 fillShape 分形，下划线 / 删除线 / 框 / 着重号各自叠加（W6-A 通道）。
            rectsFor(band.startOffset, band.endOffset).forEach { rect ->
                drawBandDecor(rect = rect, style = band.style, fill = fill)
            }
        }
        if (draft != null) {
            // 中段底色：只作「选中面」提示，压到 8% 不抢正文；两端守手柄格。
            val wash = InkTokens.textAccent.copy(alpha = DRAFT_WASH_ALPHA)
            rectsFor(draft.start.offset, draft.end.offset).forEach { rect ->
                drawRect(color = wash, topLeft = rect.topLeft, size = rect.size)
            }
            anchorRect(draft.start.offset)?.let { drawHandle(it) }
            anchorRect(draft.end.offset)?.let { drawHandle(it) }
        }
    }
}

/**
 * 填充色：样式填充非零用填充色；零 = 无底色（装饰线通道承担，旧 `HighlightStyle.isEmpty`）。
 *
 * 取色不直接 `Color(fill)`：亮底原色直出（零回归），暗底向页底混色并压低 alpha，
 * 烛光态再降饱和偏暖 —— 详见 `InkBandColor`（W6-B 量化：夜态 3 个填充带全部 ≥4.5:1）。
 */
private fun bandFill(fill: Int, tone: PageTone, candlelight: Boolean): Color = when {
    fill == 0 -> Color.Transparent
    candlelight -> bandColorCandle(fill)
    else -> bandColorOn(tone, fill)
}

/** 手柄锚点框：起终点共用字位框；手柄收口由 View 层光标图标通道绘制。 */
private fun DrawScope.drawHandle(anchor: Rect) {
    drawRect(
        color = InkTokens.textAccent.copy(alpha = HANDLE_ALPHA),
        topLeft = anchor.topLeft,
        size = anchor.size,
    )
}

/** 选区中段底色透明度（观感复检 P0-3 建议区间 0.08–0.12，取中值）。 */
private const val DRAFT_WASH_ALPHA: Float = 0.10f

/** 选区两端手柄格透明度（维持基线 0.55，识别度优先）。 */
private const val HANDLE_ALPHA: Float = 0.55f
