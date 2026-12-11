package io.legado.app.ui.book.read.ink

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.InkHalfSheet

/**
 * 书摘卡半屏（长计划 N-019 的 UI 面）。
 *
 * 为什么不做成「弹个 Toast 说已复制」：书摘是用户唯一会主动分享出去的东西，
 * 必须让他先看见卡片长什么样（书名 / 章名 / 原文 / 日期四要素）再决定发不发。
 *
 * 口径：
 *  - 数据只吃 [ShareCardText.build] 的产物；原文为空时上游返回 null，本件直接不组合（不留空卡）；
 *  - 四要素缺位已在 data 层兜底成「未命名书籍」等文案，本件不再判空，避免两处口径分叉；
 *  - 「复制」「分享」两个入口都给 48dp 可点区，并挂 Role.Button（TalkBack 念「按钮」）。
 *
 * @param data 卡片数据；null 表示当前页没有可摘内容，整层不出现。
 */
@Composable
fun InkShareCardSheet(
    visible: Boolean,
    data: ShareCardData?,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
) {
    if (!visible || data == null) return

    BackHandler(enabled = visible) { onDismiss() }

    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        dialog = true,
        content = {
            Column(modifier = Modifier.fillMaxWidth()) {
                BasicText(
                    text = "《${data.bookName}》",
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 15.sp,
                        color = InkTokens.textPrimary,
                    ),
                )
                Spacer(Modifier.height(4.dp))
                BasicText(
                    text = data.chapterTitle,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 12.sp,
                        color = InkTokens.TEXT_SECONDARY,
                    ),
                )
                Spacer(Modifier.height(12.dp))
                BasicText(
                    text = data.excerpt,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 16.sp,
                        color = InkTokens.textPrimary,
                    ),
                )
                if (data.truncated) {
                    Spacer(Modifier.height(4.dp))
                    BasicText(
                        // 截断必须说出来：用户以为分享的是整段，收到的人只看到 120 字会以为丢字。
                        text = "· 原文较长，卡片只取前 ${ShareCardText.MAX_EXCERPT_CHARS} 字",
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 11.sp,
                            color = InkTokens.TEXT_SECONDARY,
                        ),
                    )
                }
                Spacer(Modifier.height(10.dp))
                BasicText(
                    text = data.dateText,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 11.sp,
                        color = InkTokens.TEXT_SECONDARY,
                    ),
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CardAction(label = "复制", a11y = "复制书摘文字", onClick = onCopy)
                    CardAction(label = "分享", a11y = "分享这张书摘卡", onClick = onShare)
                }
            }
        },
    )
}

/** 卡片底部动作：48dp 可点区 + 按钮角色，视觉上只是一行小红字。 */
@Composable
private fun CardAction(label: String, a11y: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .sizeIn(minWidth = InkTokens.MIN_TOUCH_TARGET_DP, minHeight = InkTokens.MIN_TOUCH_TARGET_DP)
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = a11y
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 14.sp,
                color = InkTokens.TEXT_ACCENT,
            ),
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}
