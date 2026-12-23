package io.legado.app.ui.components.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.HapticCue
import io.legado.app.ui.components.InkAnimatedVisibility
import io.legado.app.ui.components.rememberHapticCueDispatcher
import io.legado.app.ui2.typo.typeface.TypographyTokens

/**
 * 分组头行族列表项。
 *
 * 归并自旧布局：`item_group_manage`（组名 + 编辑 / 删除文本动作）、
 * `item_book_group_manage`（组名 + 编辑 + 显隐开关）、`item_find_book`
 * （分组名 + 下拉 / 箭头 + 可折叠标签 chips）。骨架：标题行 + 可选尾部控件；差异在控件类型。
 */
enum class GroupControl {
    /** 编辑 + 删除文本动作（旧 `item_group_manage`）。 */
    EDIT_DELETE,

    /** 编辑 + 显隐开关（旧 `item_book_group_manage`）。 */
    EDIT_SWITCH,

    /** 下拉选择 + 展开箭头，下挂标签 chips（旧 `item_find_book`）。 */
    SPINNER_ARROW,
}

/**
 * @param title 分组名。
 * @param control 尾部控件类型。
 * @param switchChecked 显隐开关状态（EDIT_SWITCH 用）。
 * @param options 下拉选项（SPINNER_ARROW 用）。
 * @param selectedIndex 当前选项下标（SPINNER_ARROW 用）。
 * @param chips 折叠标签（SPINNER_ARROW 用）；空列表不画标签区。
 * @param expanded chips 区是否展开。
 * @param onEdit 编辑动作。
 * @param onDelete 删除动作。
 * @param onSwitch 开关切换。
 * @param onSelect 下拉选择。
 * @param onExpand 展开箭头点击。
 */
@Composable
fun GroupHeaderRow(
    title: String,
    modifier: Modifier = Modifier,
    control: GroupControl = GroupControl.EDIT_DELETE,
    switchChecked: Boolean = false,
    options: List<String> = emptyList(),
    selectedIndex: Int = 0,
    chips: List<String> = emptyList(),
    expanded: Boolean = true,
    onEdit: () -> Unit = {},
    onDelete: (() -> Unit)? = null,
    onSwitch: (() -> Unit)? = null,
    onSelect: ((Int) -> Unit)? = null,
    onExpand: (() -> Unit)? = null,
) {
    // J-7 通用触感：分组头展开箭头轻击档；空回调被 clickable 闸拦下不触发。
    val hapticCue = rememberHapticCueDispatcher()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 15.sp,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.TITLE),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            when (control) {
                GroupControl.EDIT_DELETE -> {
                    ActionText("编辑", onEdit)
                    if (onDelete != null) ActionText("删除", onDelete)
                }

                GroupControl.EDIT_SWITCH -> {
                    ActionText("编辑", onEdit)
                    Spacer(Modifier.size(6.dp))
                    SwitchSlot(switchChecked, onSwitch)
                }

                GroupControl.SPINNER_ARROW -> {
                    val option = options.getOrNull(selectedIndex).orEmpty()
                    if (option.isNotEmpty()) {
                        BasicText(
                            text = option,
                            style = TextStyle(
                                color = ComponentTokens.textSecondary,
                                fontSize = 13.sp,
                                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.size(6.dp))
                    }
                    RowGlyph(
                        glyph = RowGlyph.ARROW,
                        tint = ComponentTokens.textSecondary,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable(enabled = onExpand != null) {
                                hapticCue(HapticCue.TAP)
                                onExpand?.invoke()
                            },
                    )
                }
            }
        }

        InkAnimatedVisibility(
            visible = control == GroupControl.SPINNER_ARROW && expanded && chips.isNotEmpty(),
        ) {
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                chips.take(4).forEach { chip ->
                    Box(
                        Modifier
                            .background(
                                ComponentTokens.bgSurface,
                                RoundedCornerShape(ComponentTokens.bubbleRadius),
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        BasicText(
                            text = chip,
                            style = TextStyle(
                                color = ComponentTokens.textSecondary,
                                fontSize = 12.sp,
                                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionText(label: String, onClick: () -> Unit) {
    // J-7 通用触感：文本动作轻击档。
    val hapticCue = rememberHapticCueDispatcher()
    BasicText(
        text = label,
        style = TextStyle(
            color = ComponentTokens.textPrimary,
            fontSize = 13.sp,
            fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
        ),
        modifier = Modifier
            .clickable(onClick = {
                hapticCue(HapticCue.TAP)
                onClick()
            })
            .padding(horizontal = 8.dp, vertical = 6.dp),
        maxLines = 1,
    )
}

@Composable
private fun SwitchSlot(checked: Boolean, onSwitch: (() -> Unit)?) {
    // J-7 通用触感：显隐开关勾选档；空回调被 clickable 闸拦下不触发。
    val hapticCue = rememberHapticCueDispatcher()
    Box(
        modifier = Modifier
            .size(width = 38.dp, height = 22.dp)
            .clickable(enabled = onSwitch != null, onClick = {
                hapticCue(HapticCue.CHECK)
                onSwitch?.invoke()
            })
            .background(
                if (checked) ComponentTokens.brandGold else ComponentTokens.bgSurface,
                androidx.compose.foundation.shape.CircleShape,
            ),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .padding(horizontal = 2.dp)
                .size(18.dp)
                .background(ComponentTokens.bgPage, androidx.compose.foundation.shape.CircleShape),
        )
    }
}
