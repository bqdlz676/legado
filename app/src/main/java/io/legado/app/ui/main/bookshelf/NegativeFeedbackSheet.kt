package io.legado.app.ui.main.bookshelf

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.feedback.NegativeFeedbackPolicy
import io.legado.app.core.feedback.NegativeReason
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkHalfSheet

/**
 * NAV-NEG-01 书架条目负反馈半屏：原因选择 + 撤销入口 + 生效范围文案。
 *
 * 条目口径（§6.6 NAV-NEG-01）：不再推荐 → 选择原因 → 将减少类似推荐；反馈可查看 / 撤销；
 * 负反馈只存本地，不泄露到公开书评。本件只陈列原因与回传回调，登记 / 撤销 / 降权判定
 * 归 [io.legado.app.help.feedback.NegativeFeedbackStore] 与 core 内核。
 *
 * @param visible 菜单在场态；false 不组合遮罩与条目。
 * @param book 当前反馈条目；null 整层不出现。
 * @param suppressed 该书是否已有生效中的负反馈；true 时展示撤销入口。
 * @param onFeedback 选定原因后回调（书 + 原因）；落盘由宿主经存储件完成。
 * @param onUndo 撤销已生效负反馈回调；条目留档，不物理删除。
 * @param onDismiss 遮罩 / 返回 / 下拉关闭请求。
 */
@Composable
fun NegativeFeedbackSheet(
    visible: Boolean,
    book: ShelfBookUi?,
    suppressed: Boolean,
    onFeedback: (ShelfBookUi, NegativeReason) -> Unit,
    onUndo: (ShelfBookUi) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible || book == null) return

    BackHandler(enabled = visible) { onDismiss() }

    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        dialog = true,
        content = {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BasicText(
                    text = book.title,
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 16.sp,
                        fontFamily = InkFonts.composeTitleFamily,
                    ),
                )

                // 已生效条目：撤销入口置顶；撤销后记录留档，不再参与推荐降权。
                if (suppressed) {
                    InkButton(
                        text = "撤销反馈",
                        onClick = { onUndo(book) },
                        variant = InkButtonVariant.GHOST,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                NegativeReason.entries.forEach { reason ->
                    InkButton(
                        text = reason.label,
                        onClick = { onFeedback(book, reason) },
                        variant = InkButtonVariant.SECONDARY,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                BasicText(
                    text = NegativeFeedbackPolicy.SCOPE_LABEL,
                    style = TextStyle(
                        color = ComponentTokens.textTertiary,
                        fontSize = 12.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        },
    )
}
