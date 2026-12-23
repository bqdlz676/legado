package io.legado.app.ui.components.list

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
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
import io.legado.app.ui.components.rememberHapticCueDispatcher
import io.legado.app.ui2.typo.typeface.TypographyTokens

/**
 * 胶囊芯片族列表项。
 *
 * 归并自旧布局：`item_fillet_text`（可点芯片）、`item_fillet_complete_text`（自动补全芯片）。
 * 骨架：圆角胶囊底衬 + 一行文案；可编辑变体预留提交回调，宿主挂补全建议源。
 */

/**
 * @param label 芯片文案。
 * @param editable 是否为自动补全变体（旧 `AutoCompleteTextView`）；仅影响语义与提交槽位。
 * @param onClick 芯片点击。
 * @param onSubmit 可编辑变体的提交回调；null 表示只读芯片。
 */
@Composable
fun ChipRow(
    label: String,
    modifier: Modifier = Modifier,
    editable: Boolean = false,
    onClick: () -> Unit = {},
    onSubmit: (() -> Unit)? = null,
) {
    // J-7 通用触感：芯片轻击档。
    val hapticCue = rememberHapticCueDispatcher()
    Box(
        modifier = modifier
            .background(ComponentTokens.bgSurface, RoundedCornerShape(ComponentTokens.buttonRadius))
            .border(1.dp, ComponentTokens.colorDivider, RoundedCornerShape(ComponentTokens.buttonRadius))
            .clickable(onClick = {
                hapticCue(HapticCue.TAP)
                onClick()
            })
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 14.sp,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
