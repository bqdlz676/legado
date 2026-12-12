package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 选区粒度切换条（W3-A 独立件，回调式，不持有宿主状态）：
 * 把 [InkSelectionLevel] 的**全部**取值渲染为等宽小胶囊，当前项高亮；
 * 点胶囊即回调 [onPick]。
 *
 * 视觉口径对齐既有 `InkSelectionLayer.SelectionMenuBar`：
 *  - 颜色只取 [InkTokens]，本件不声明任何色值字面量；
 *  - 不引 material / material3，不画 Material 阴影，按压不做 ripple。
 *
 * 枚举取值以基线 `InkSelectionModel.kt` 原文为准（见同目录《取证.md》）：
 *  `GLYPH` / `WORD` / `PARAGRAPH`（字 / 词 / 段三级，无「句」档）。
 *
 * @param current 当前生效粒度。
 * @param onPick 点中某个胶囊时回调，回传被点中的粒度。
 */
@Composable
fun InkLevelSwitch(
    current: InkSelectionLevel,
    onPick: (InkSelectionLevel) -> Unit,
) {
    Row(
        modifier = Modifier
            .background(InkTokens.BG_SURFACE, RoundedCornerShape(SWITCH_CORNER))
            .padding(horizontal = SWITCH_H_PADDING, vertical = SWITCH_V_PADDING),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InkSelectionLevel.entries.forEach { level ->
            LevelPill(
                label = level.label(),
                selected = level == current,
                modifier = Modifier.padding(horizontal = PILL_GAP),
            ) {
                onPick(level)
            }
        }
    }
}

/**
 * 单颗等宽胶囊：选中态墨色底 + 绢帛字，未选中透明底 + 茶褐字。
 *
 * 命中区与视觉分离：外层容器按 48dp × 48dp 最小触控目标撑开（Material 无障碍指南），
 * 内层胶囊保留原视觉尺寸（宽 [PILL_WIDTH]、原纵向内边距），观感不变。
 *
 * @param label 粒度中文名（见 [InkSelectionLevel.label]）。
 */
@Composable
private fun LevelPill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onPick: () -> Unit,
) {
    // 改前：胶囊视觉高约 24.8dp（14sp 字 + 上下各 4dp 内边距），命中区即视觉尺寸；
    // 改后：外层命中区最小 48dp × 48dp，内层视觉胶囊宽高不变。
    // 语义读取不能用同名形参直接赋值：`semantics{}` 接收者上也有 `selected` 扩展属性，
    // 且其 getter 会抛（Compose 语义属性读即抛），直接写 `selected = selected` 会自读自抛。
    val isSelectedSnapshot = selected
    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics {
                role = Role.Button
                contentDescription = label
                this.selected = isSelectedSnapshot
            }
            .clickable(onClick = onPick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(PILL_WIDTH)
                .background(
                    color = if (selected) InkTokens.TEXT_PRIMARY else InkTokens.BG_SURFACE,
                    shape = RoundedCornerShape(PILL_CORNER),
                )
                .padding(horizontal = PILL_H_PADDING, vertical = PILL_V_PADDING),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = label,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = PILL_TEXT_SIZE,
                    color = if (selected) InkTokens.BG_SURFACE else InkTokens.TEXT_SECONDARY,
                ),
            )
        }
    }
}

/** 粒度中文名：与基线枚举一一对应，档序沿用枚举声明序。 */
private fun InkSelectionLevel.label(): String = when (this) {
    InkSelectionLevel.GLYPH -> "字"
    InkSelectionLevel.WORD -> "词"
    InkSelectionLevel.PARAGRAPH -> "段"
}

// ─────────────────────────── 尺寸常量（dp / sp） ───────────────────────────

/** 切换条圆角（与菜单 `MENU_CORNER` 同阶梯，不引新 token）。 */
private val SWITCH_CORNER: Dp = 8.dp

/** 切换条横向 / 纵向内边距。 */
private val SWITCH_H_PADDING: Dp = 4.dp
private val SWITCH_V_PADDING: Dp = 4.dp

/** 胶囊等宽（三档同宽，文字居中）。 */
private val PILL_WIDTH: Dp = 44.dp

/** 胶囊之间横向间距。 */
private val PILL_GAP: Dp = 4.dp

/** 胶囊圆角。 */
private val PILL_CORNER: Dp = 6.dp

/** 胶囊横向 / 纵向内边距。 */
private val PILL_H_PADDING: Dp = 10.dp
private val PILL_V_PADDING: Dp = 4.dp

/** 胶囊字号（sp）。 */
private val PILL_TEXT_SIZE = 14.sp
