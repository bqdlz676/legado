package io.legado.app.ui.main.bookshelf

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.feedback.NegativeReason
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.components.ComponentTokens

/**
 * 落文 · 书架条目动作半屏（X48）。
 *
 * 长按书架卡片在此收口。条目口径（R-S-934「长按菜单＝置顶/导出批注/删除（竖排三行）」）：
 *  - 置顶：把本排到书架最前（order 置顶，宿主回调落库）；
 *  - 导出批注集：收集本划线 / 批注 / 书签，导出批注集（宿主回调落盘分享）；
 *  - 生成书摘卡：走书摘卡主链（预览 → 离屏位图 → 落盘分享），不另写导出；
 *  - 换源对比：既有 X22 换源半屏入口原样保留，不砍；
 *  - 不再推荐：负反馈入口，进原因选择半屏；登记 / 撤销 / 降权判定交存储件与 core 内核；
 *  - 删除：回收本卡（既有右滑删除同一条回调链）。
 *
 * 本件只陈列动作与回传条目，不读数据库、不碰书籍实体；书目字段只取展示模型 [ShelfBookUi]。
 *
 * @param visible 菜单在场态；false 不组合遮罩与条目。
 * @param book 当前长按条目；null 整层不出现。
 * @param onPinBook 点「置顶」。
 * @param onExportAnnotations 点「导出批注集」。
 * @param onShareCard 点「生成书摘卡」。
 * @param onCompare 点「换源对比」（既有入口）。
 * @param onDeleteBook 点「删除」。
 * @param onNegativeFeedback 点「不再推荐」并选定原因；null 时该行不进入组合树。
 * @param onUndoFeedback 撤销已生效负反馈；null 时撤销入口不挂回调。
 * @param isSuppressed 查询条目是否已有生效中的负反馈；供原因半屏决定撤销入口。
 * @param onDismiss 遮罩 / 返回 / 下拉关闭请求。
 */
@Composable
fun ShelfCardActionSheet(
    visible: Boolean,
    book: ShelfBookUi?,
    onPinBook: (ShelfBookUi) -> Unit,
    onExportAnnotations: (ShelfBookUi) -> Unit,
    onShareCard: (ShelfBookUi) -> Unit,
    onCompare: (ShelfBookUi) -> Unit,
    onDeleteBook: (ShelfBookUi) -> Unit,
    onNegativeFeedback: ((ShelfBookUi, NegativeReason) -> Unit)? = null,
    onUndoFeedback: ((ShelfBookUi) -> Unit)? = null,
    isSuppressed: (ShelfBookUi) -> Boolean = { false },
    onDismiss: () -> Unit,
) {
    if (!visible || book == null) return

    BackHandler(enabled = visible) { onDismiss() }

    // 原因选择半屏待决条目；null 表示未展开。撤 / 选后回置 null，不残留上一本书键。
    var reasonTarget by remember { mutableStateOf<ShelfBookUi?>(null) }

    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        dialog = true,
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BasicText(
                    text = book.title,
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 16.sp,
                        fontFamily = InkFonts.composeTitleFamily,
                    ),
                    modifier = Modifier.padding(vertical = 4.dp),
                )
                InkButton(
                    text = "置顶",
                    onClick = { onPinBook(book) },
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.fillMaxWidth(),
                )
                InkButton(
                    text = "导出批注集",
                    onClick = { onExportAnnotations(book) },
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.fillMaxWidth(),
                )
                InkButton(
                    text = "生成书摘卡",
                    onClick = { onShareCard(book) },
                    variant = InkButtonVariant.PRIMARY,
                    modifier = Modifier.fillMaxWidth(),
                )
                InkButton(
                    text = "换源对比",
                    onClick = { onCompare(book) },
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.fillMaxWidth(),
                )
                // 负反馈入口：宿主不传回调时该行不进组合树，既有条目行为不变。
                if (onNegativeFeedback != null) {
                    InkButton(
                        text = "不再推荐",
                        onClick = { reasonTarget = book },
                        variant = InkButtonVariant.SECONDARY,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                InkButton(
                    text = "删除",
                    onClick = { onDeleteBook(book) },
                    variant = InkButtonVariant.GHOST,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    )

    // 原因选择 / 撤销半屏：叠在动作半屏之上；反馈落盘由宿主经存储件完成，本件不直连 SP。
    NegativeFeedbackSheet(
        visible = reasonTarget != null,
        book = reasonTarget,
        suppressed = reasonTarget?.let(isSuppressed) ?: false,
        onFeedback = { target, reason ->
            onNegativeFeedback?.invoke(target, reason)
            reasonTarget = null
        },
        onUndo = { target ->
            onUndoFeedback?.invoke(target)
            reasonTarget = null
        },
        onDismiss = { reasonTarget = null },
    )
}
