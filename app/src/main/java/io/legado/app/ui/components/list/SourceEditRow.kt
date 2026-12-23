package io.legado.app.ui.components.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.typo.typeface.TypographyTokens

/**
 * 规则编辑行族列表项。
 *
 * 归并自旧布局：`item_source_edit`（TextInputLayout + 多行 CodeView）。
 * 骨架：绢帛底衬多行编辑区；宿主挂高亮 / 补全端口，组件只收口文案与令牌色。
 */

/**
 * @param text 当前编辑文案。
 * @param hint 占位文案。
 * @param onTextChange 文案变更回调。
 */
@Composable
fun SourceEditRow(
    text: String,
    modifier: Modifier = Modifier,
    hint: String = "",
    onTextChange: (String) -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ComponentTokens.bgSurface, RoundedCornerShape(ComponentTokens.bubbleRadius))
            .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        BasicTextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier.fillMaxWidth(),
            textStyle = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 14.sp,
                // 等宽编号角色：族取自 MONO token（缺失回落系统 monospace）。
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.MONO),
            ),
            minLines = 3,
            maxLines = Int.MAX_VALUE,
            decorationBox = { inner ->
                if (text.isEmpty() && hint.isNotEmpty()) {
                    androidx.compose.foundation.text.BasicText(
                        text = hint,
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontSize = 14.sp,
                            fontFamily = TypographyTokens.resolveFamily(TypographyTokens.MONO),
                        ),
                    )
                }
                inner()
            },
        )
    }
}
