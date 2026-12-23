package io.legado.app.ui.components.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.HapticCue
import io.legado.app.ui.components.rememberHapticCueDispatcher
import io.legado.app.ui2.typo.typeface.TypographyTokens

/**
 * 文本卡片族列表项。
 *
 * 归并自旧布局：`item_bookmark`（章节 / 书目 / 摘录三行）、`item_highlight`（色条 + 三行）、
 * `item_search_list`（单条搜索建议文本卡）。骨架：绢帛卡片 + 文案列；左侧可选色条。
 */

/**
 * @param title 主标题（章节名 / 书签章节）。
 * @param lines 次级文案行（书目 / 摘录 / 备注）。
 * @param accentBar 左侧色条颜色；null 不画色条（书签 / 建议卡口径）。
 * @param onRow 卡片点击。
 */
@Composable
fun TextCard(
    title: String,
    modifier: Modifier = Modifier,
    lines: List<String> = emptyList(),
    accentBar: Color? = null,
    onRow: () -> Unit = {},
) {
    // J-7 通用触感：文本卡轻击档。
    val hapticCue = rememberHapticCueDispatcher()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(ComponentTokens.bgSurface, RoundedCornerShape(ComponentTokens.cardRadius))
            .clickable(onClick = {
                hapticCue(HapticCue.TAP)
                onRow()
            })
            .padding(12.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        if (accentBar != null) {
            Box(
                Modifier
                    .width(4.dp)
                    .padding(end = 8.dp)
                    .background(accentBar, RoundedCornerShape(2.dp)),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 14.sp,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            lines.forEach { line ->
                BasicText(
                    text = line,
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
