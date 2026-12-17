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
    onDismiss: () -> Unit,
) {
    if (!visible || book == null) return

    BackHandler(enabled = visible) { onDismiss() }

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
                InkButton(
                    text = "删除",
                    onClick = { onDeleteBook(book) },
                    variant = InkButtonVariant.GHOST,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    )
}
