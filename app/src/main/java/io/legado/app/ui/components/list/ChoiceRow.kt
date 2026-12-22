package io.legado.app.ui.components.list

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.HapticCue
import io.legado.app.ui.components.rememberHapticCueDispatcher
import io.legado.app.ui2.typo.typeface.TypographyTokens

/**
 * 可选态单行族列表项。
 *
 * 归并自旧布局：`item_check_box`、`item_font`、`item_group_select`、`item_highlight_channel`、
 * `item_icon_preference`、`item_login_toggle`、`item_source_edit_check_box`、`item_selector_single`、
 * `item_fillet_selector_single`、`item_spinner_dropdown`。
 *
 * 骨架：左侧选择控件 + 主文案 + 可选尾部动作（编辑 / 附加 / 调色板 / 下拉箭头）。
 * 成员差异只在控件类型与尾部槽位；控件不引 Material 主题，自绘档位。
 */
enum class ChoiceKind {
    /** 复选框（旧 `ThemeCheckBox`）。 */
    CHECKBOX,

    /** 单选圆点（旧 `ThemeRadioButton`）。 */
    RADIO,

    /** 开关（旧 `ThemeSwitch` / `InkSwitchView`）。 */
    SWITCH,

    /** 选中对勾尾部（旧 `item_font` 的 `iv_checked`）。 */
    CHECK_MARK,

    /** 标签 + 下拉选择（旧 `AppCompatSpinner` 两变体）。 */
    SPINNER,

    /** 复选 + 颜色样本块（旧 `item_highlight_channel`）。 */
    SWATCH,
}

/**
 * @param label 主文案。
 * @param kind 选择控件类型。
 * @param checked 复选 / 开关 / 单选是否选中。
 * @param selected 对勾态是否点亮（CHECK_MARK 用）。
 * @param iconPainter 左侧图标画笔（旧 `item_icon_preference` 的 `icon`），null 不画。
 * @param swatchColor 样本块颜色（SWATCH 用），null 画空槽位。
 * @param options 下拉选项（SPINNER 用）；快照态可空。
 * @param selectedIndex 当前选项下标（SPINNER 用）。
 * @param actionLabel 尾部动作文案（编辑 / 附加 / 调节），null 不画动作槽。
 * @param fillet 胶囊底衬（旧 `item_fillet_selector_single` 圆角底）。
 * @param divider 底部发丝分隔线（旧 `item_source_edit_check_box`）。
 * @param onToggle 控件切换回调；SPINNER 下不触发。
 * @param onAction 尾部动作回调。
 * @param onSelect 下拉选项选择回调。
 */
@Composable
fun ChoiceRow(
    label: String,
    modifier: Modifier = Modifier,
    kind: ChoiceKind = ChoiceKind.CHECKBOX,
    checked: Boolean = false,
    selected: Boolean = false,
    iconPainter: Painter? = null,
    swatchColor: Color? = null,
    options: List<String> = emptyList(),
    selectedIndex: Int = 0,
    actionLabel: String? = null,
    fillet: Boolean = false,
    divider: Boolean = false,
    onToggle: () -> Unit = {},
    onAction: (() -> Unit)? = null,
    onSelect: ((Int) -> Unit)? = null,
) {
    // J-7 勾选 / 单选 / 开关切换触感：CHECK 档；尾部动作槽不触发本行触感。
    val hapticCue = rememberHapticCueDispatcher()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(if (fillet) RoundedCornerShape(ComponentTokens.bubbleRadius) else RoundedCornerShape(0.dp))
            .background(if (fillet) ComponentTokens.bgSurface else Color.Transparent)
            // J-11 合并后代节点：标签 + 取值 + 状态播报为单个焦点节点。
            .semantics(mergeDescendants = true) {
                val resolvedRole = when (kind) {
                    ChoiceKind.CHECKBOX -> Role.Checkbox
                    ChoiceKind.RADIO -> Role.RadioButton
                    ChoiceKind.SWITCH -> Role.Switch
                    else -> null
                }
                if (resolvedRole != null) {
                    role = resolvedRole
                    toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
                }
            }
            .clickable(onClick = {
                hapticCue(HapticCue.CHECK)
                if (kind == ChoiceKind.SPINNER) onSelect?.invoke(selectedIndex) else onToggle()
            })
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        when (kind) {
            ChoiceKind.CHECKBOX -> ChoiceBox(checked)
            ChoiceKind.RADIO -> ChoiceRadio(checked)
            ChoiceKind.SWITCH -> ChoiceSwitch(checked)
            ChoiceKind.SWATCH -> ChoiceBox(checked)
            ChoiceKind.CHECK_MARK, ChoiceKind.SPINNER -> Unit
        }

        if (iconPainter != null) {
            Spacer(Modifier.size(10.dp))
            androidx.compose.foundation.Image(
                painter = iconPainter,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        }

        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = if (kind == ChoiceKind.CHECKBOX || kind == ChoiceKind.RADIO ||
                    kind == ChoiceKind.SWITCH || kind == ChoiceKind.SWATCH) 10.dp else 0.dp),
        )

        when (kind) {
            ChoiceKind.SPINNER -> {
                val option = options.getOrNull(selectedIndex).orEmpty()
                BasicText(
                    text = option,
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 14.sp,
                        fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
                    ),
                    maxLines = 1,
                )
                Spacer(Modifier.size(6.dp))
                ChoiceChevron()
            }

            ChoiceKind.CHECK_MARK -> if (selected) ChoiceCheck()

            ChoiceKind.SWATCH -> {
                Spacer(Modifier.size(8.dp))
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                        .background(swatchColor ?: ComponentTokens.bgSurface)
                        .border(1.dp, ComponentTokens.colorDivider, RoundedCornerShape(ComponentTokens.bubbleRadius)),
                )
            }

            else -> Unit
        }

        if (actionLabel != null) {
            Spacer(Modifier.size(10.dp))
            BasicText(
                text = actionLabel,
                style = TextStyle(
                    color = ComponentTokens.textAccent,
                    fontSize = 13.sp,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
                ),
                modifier = Modifier.clickable(enabled = onAction != null) { onAction?.invoke() },
                maxLines = 1,
            )
        }
    }

    if (divider) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(ComponentTokens.colorDivider),
        )
    }
}

@Composable
private fun ChoiceBox(checked: Boolean) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (checked) ComponentTokens.textAccent else Color.Transparent)
            .border(1.dp, ComponentTokens.textSecondary, RoundedCornerShape(4.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) ChoiceCheck()
    }
}

@Composable
private fun ChoiceRadio(checked: Boolean) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .border(1.dp, ComponentTokens.textSecondary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(ComponentTokens.textAccent),
            )
        }
    }
}

@Composable
private fun ChoiceSwitch(checked: Boolean) {
    Box(
        modifier = Modifier
            .width(38.dp)
            .height(22.dp)
            .clip(CircleShape)
            .background(if (checked) ComponentTokens.brandGold else ComponentTokens.bgSurface)
            .border(1.dp, ComponentTokens.colorDivider, CircleShape),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .padding(horizontal = 2.dp)
                .size(18.dp)
                .clip(CircleShape)
                .background(ComponentTokens.bgPage),
        )
    }
}

@Composable
private fun ChoiceCheck() {
    androidx.compose.foundation.Canvas(Modifier.size(14.dp)) {
        val check = androidx.compose.ui.graphics.Path().apply {
            moveTo(size.width * 0.15f, size.height * 0.55f)
            lineTo(size.width * 0.42f, size.height * 0.82f)
            lineTo(size.width * 0.85f, size.height * 0.25f)
        }
        drawPath(
            check,
            Color.White,
            style = Stroke(
                width = size.width * 0.16f,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
            ),
        )
    }
}

@Composable
private fun ChoiceChevron() {
    BasicText(
        text = "›",
        style = TextStyle(
            color = ComponentTokens.textSecondary,
            fontSize = 16.sp,
            fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
        ),
    )
}
