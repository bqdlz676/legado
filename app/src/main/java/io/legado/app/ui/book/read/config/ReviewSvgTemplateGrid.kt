package io.legado.app.ui.book.read.config

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.EasternTokens
import io.legado.app.utils.SvgUtils

/**
 * 批注 SVG 模板网格条目快照。实体与落库归宿主 [ReadBookConfig.durConfig.reviewIconSvgTemplates]，
 * 本组件只做纯展示；`selected` 标记当前套用的模板。
 */
data class ReviewSvgTemplateUi(
    val name: String,
    val svg: String,
    val selected: Boolean,
)

/** 预览格边长（dp），对齐旧适配器 48dp 预览位。 */
private val reviewPreviewSize = 48.dp

/**
 * 批注图标 SVG 模板三列预览网格（补回 R19/R26 挂账「批注 SVG 模板预览网格」）。
 *
 * 预览渲染口径：模板 svg 内 `{{count}}` 占位符先回填样例数量 `88`（与旧适配器
 * `convert` 同一回填值），再走 [SvgUtils.createBitmapFromSvgText] 解码位图；
 * 解码结果按 `svg` remember 缓存，同一条目不重复解码。
 *
 * 交互：点按套用 [onApply]；长按弹宿主操作菜单 [onLongClick]（重命名 / 另存 / 删除）。
 *
 * @param templates 模板快照列表，空列表展示空态提示行。
 * @param onApply 点按套用该模板，写回当前选中。
 * @param onLongClick 长按条目，宿主弹操作菜单。
 */
@Composable
fun ReviewSvgTemplateGrid(
    templates: List<ReviewSvgTemplateUi>,
    onApply: (ReviewSvgTemplateUi) -> Unit,
    onLongClick: (ReviewSvgTemplateUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (templates.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                    .background(ComponentTokens.bgSurface)
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.text.BasicText(
                    "No review templates",
                    style = TextStyle(
                        color = ComponentTokens.textTertiary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.SansSerif,
                    ),
                )
            }
            return
        }
        templates.chunked(3).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { item ->
                    ReviewSvgTemplateCell(
                        item = item,
                        onApply = { onApply(item) },
                        onLongClick = { onLongClick(item) },
                        modifier = Modifier.weight(1f),
                    )
                }
                // 行尾补足三列等宽空位，避免末行单元格被拉伸占满。
                repeat(3 - rowItems.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ReviewSvgTemplateCell(
    item: ReviewSvgTemplateUi,
    onApply: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 占位回填 88 后解码预览位图；解码失败（非法 SVG）回退空预览，不阻断网格。
    val preview = remember(item.svg) {
        val resolvedSvg = item.svg.replace("{{count}}", "88")
        SvgUtils.createBitmapFromSvgText(resolvedSvg, 48, 48)?.asImageBitmap()
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .background(ComponentTokens.bgSurface)
            .border(
                1.dp,
                if (item.selected) ComponentTokens.brandGold else EasternTokens.goldStroke,
                RoundedCornerShape(ComponentTokens.bubbleRadius),
            )
            .combinedClickable(onClick = onApply, onLongClick = onLongClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (preview != null) {
                Image(
                    bitmap = preview,
                    contentDescription = item.name,
                    modifier = Modifier.size(reviewPreviewSize),
                )
            }
            androidx.compose.foundation.text.BasicText(
                item.name,
                maxLines = 1,
                style = TextStyle(
                    color = if (item.selected) ComponentTokens.textAccent
                    else ComponentTokens.textPrimary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.SansSerif,
                ),
            )
        }
    }
}
