package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.HighlightStyle

/**
 * 高亮样式选择面板（W3-A 独立件，回调式，不持有宿主状态）：
 * 把候选 [HighlightStyle] 排成一排横向可滚动色块，点选即回调 [onPick]；
 * 选中态以色块描边标出。
 *
 * 视觉口径对齐既有 `InkSelectionLayer.SelectionMenuBar`：
 *  - 底色 / 文字色只取 [InkTokens] 与样式自身字段，本件不声明任何色值字面量；
 *  - 不引 material / material3，不画 Material 阴影，按压不做 ripple。
 *
 * 标识口径（基线取证，详见同目录《取证.md》）：
 *  `HighlightStyle` 是纯 data class，**没有** `id` / `name` / `title` 之类标识字段，
 *  身份按结构相等（data class `equals`）判定；故 `selected` 形参类型为当前样式实例
 *  [HighlightStyle]?，比较用 `==`，而不是字符串或序号。
 *
 * @param styles 候选样式列表（基线通常传 `HighlightStyles.presets`）。
 * @param selected 当前生效样式；null = 暂无选中。
 * @param onPick 点中某个色块时回调，回传被点中的样式实例。
 * @param onDismiss 面板关闭回调；本件不自行触发，由宿主在点选后关闭面板。
 */
@Composable
fun InkStylePanel(
    styles: List<HighlightStyle>,
    selected: HighlightStyle?,
    onPick: (HighlightStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .background(InkTokens.BG_SURFACE, RoundedCornerShape(PANEL_CORNER))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = PANEL_H_PADDING, vertical = PANEL_V_PADDING),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        styles.forEachIndexed { index, style ->
            StyleChip(
                style = style,
                selected = style == selected,
                index = index,
                modifier = Modifier.padding(horizontal = CHIP_GAP),
            ) {
                onPick(style)
            }
        }
    }
}

/**
 * 单个样式色块：底色取样式 `fill`，样字颜色按 `textColor → underline/strike/box/emphasis`
 * 顺序兜底；选中态描一圈 [InkTokens.TEXT_PRIMARY] 边。
 *
 * @param index 在列表中的序号，仅用于无障碍兜底标签（样式无名称字段，见面板 KDoc）。
 */
@Composable
private fun StyleChip(
    style: HighlightStyle,
    selected: Boolean,
    index: Int,
    modifier: Modifier = Modifier,
    onPick: () -> Unit,
) {
    // 改前：色块视觉边长 28dp，命中区即视觉尺寸；
    // 改后：外层命中区最小 48dp × 48dp（Material 无障碍最小触控目标），内层色块仍 28dp，观感不变。
    // 语义读取不能用同名形参直接赋值：`semantics{}` 接收者上也有 `selected` 扩展属性，
    // 且其 getter 会抛（Compose 语义属性读即抛），直接写 `selected = selected` 会自读自抛。
    val isSelectedSnapshot = selected
    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics {
                role = Role.Button
                contentDescription = "样式 ${index + 1}"
                this.selected = isSelectedSnapshot
            }
            .clickable(onClick = onPick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(CHIP_SIZE)
                .background(style.swatchFillColor(), RoundedCornerShape(CHIP_CORNER))
                .styleOutline(selected),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = SWATCH_GLYPH,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = SWATCH_GLYPH_SIZE,
                    color = style.swatchMarkColor(),
                ),
            )
        }
    }
}

/** 色块描边：选中墨色 1dp，未选中透明（不画虚线 / 分隔色）。 */
private fun Modifier.styleOutline(selected: Boolean): Modifier = this.then(
    if (selected) {
        Modifier.border(
            width = OUTLINE_WIDTH,
            color = InkTokens.TEXT_PRIMARY,
            shape = RoundedCornerShape(CHIP_CORNER),
        )
    } else {
        Modifier
    },
)

/** 色块底色：`fill` 非 0 用样式底色；`fill == 0`（纯线 / 字色样式）退到绢帛面。 */
private fun HighlightStyle.swatchFillColor(): Color =
    fill.takeIf { it != 0 }?.let { Color(it) } ?: InkTokens.BG_SURFACE

/** 样字颜色：优先 `textColor`，依次回落到下划线 / 删除线 / 框 / 强调色，全空用茶褐兜底。 */
private fun HighlightStyle.swatchMarkColor(): Color {
    textColor.takeIf { it != 0 }?.let { return Color(it) }
    underline?.color?.takeIf { it != 0 }?.let { return Color(it) }
    strike?.color?.takeIf { it != 0 }?.let { return Color(it) }
    box?.color?.takeIf { it != 0 }?.let { return Color(it) }
    emphasis?.color?.takeIf { it != 0 }?.let { return Color(it) }
    return InkTokens.TEXT_SECONDARY
}

// ─────────────────────────── 尺寸常量（dp / sp） ───────────────────────────

/** 面板圆角（与菜单 `MENU_CORNER` 同阶梯，不引新 token）。 */
private val PANEL_CORNER: Dp = 8.dp

/** 面板横向 / 纵向内边距。 */
private val PANEL_H_PADDING: Dp = 8.dp
private val PANEL_V_PADDING: Dp = 6.dp

/** 色块边长。 */
private val CHIP_SIZE: Dp = 28.dp

/** 色块之间横向间距。 */
private val CHIP_GAP: Dp = 8.dp

/** 色块圆角。 */
private val CHIP_CORNER: Dp = 6.dp

/** 选中描边宽度。 */
private val OUTLINE_WIDTH: Dp = 1.dp

/** 色块内样字（单字示意，不代表样式真实字号）。 */
private const val SWATCH_GLYPH: String = "样"

/** 样字字号（sp）。 */
private val SWATCH_GLYPH_SIZE = 13.sp
