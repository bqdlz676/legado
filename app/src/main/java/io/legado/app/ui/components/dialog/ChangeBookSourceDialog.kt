package io.legado.app.ui.components.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState

/**
 * 书籍换源弹窗（对应旧 `dialog_book_change_source.xml`）。
 *
 * 旧链路口径（ChangeBookSourceDialog.kt）：
 * - 顶栏标题 = 书名，副标题 = 作者；返回键关闭；
 * - 搜索框按关键词过滤源列表；加载进度走顶部进度条；
 * - 列表行：来源名 / 作者 / 最新章节 / 本章字数 / 响应耗时；当前源朱砂浅底 + 对勾；
 *   评分正/负/中性分别显示好评 / 差评 / 中性标记；
 * - 底栏：状态文案（点击回跳到当前源）、回顶、回底。
 *
 * 本组件只收纯展示状态与回调；评分 / 当前源均由状态注入，不读 DAO / SP / Context。
 */
data class SourceRowUi(
    val key: Int,
    val originName: String,
    val author: String,
    val lastChapter: String,
    val wordCountLabel: String?,
    val respondTimeLabel: String?,
    val score: Int,
    val current: Boolean,
)

data class BookSourceState(
    val title: String,
    val subtitle: String,
    val loading: Boolean,
    val rows: List<SourceRowUi>,
    val statusLabel: String,
    val filterQuery: String = "",
    val emptyMessage: String = "暂无可用书源",
)

@Composable
fun ChangeBookSourceDialog(
    state: BookSourceState,
    onRowClick: (SourceRowUi) -> Unit,
    onFilterChange: (String) -> Unit,
    onScrollTop: () -> Unit,
    onScrollBottom: () -> Unit,
    onScrollToDur: () -> Unit,
    onBack: () -> Unit,
    onDismiss: () -> Unit,
) {
    DialogPanel {
        DialogHeader(title = state.title, subtitle = state.subtitle, onClose = onBack)

        DialogTextField(
            hint = "搜索书源",
            value = state.filterQuery,
            onValueChange = onFilterChange,
            singleLine = true,
        )

        when {
            state.loading && state.rows.isEmpty() -> Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    "搜索中…",
                    style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp),
                )
            }

            state.rows.isEmpty() -> InkEmptyState(message = state.emptyMessage, modifier = Modifier.fillMaxWidth())

            else -> LazyColumn(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(state.rows) { _, row ->
                    SourceRow(row = row, onClick = { onRowClick(row) })
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                state.statusLabel,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                    .clickableNoRipple(onScrollToDur)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
            DialogIconButton(glyph = "▲", label = "go_to_top", onClick = onScrollTop)
            DialogIconButton(glyph = "▼", label = "go_to_bottom", onClick = onScrollBottom)
        }
    }
}

@Composable
private fun SourceRow(row: SourceRowUi, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(if (row.current) ComponentTokens.colorGlow else ComponentTokens.bgSurface)
            .clickableNoRipple(onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(
                row.originName.ifBlank { "未命名来源" },
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 15.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            BasicText(
                row.author,
                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 12.sp),
            )
            if (row.lastChapter.isNotBlank()) {
                BasicText(
                    row.lastChapter,
                    style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 12.sp),
                )
            }
            if (!row.wordCountLabel.isNullOrBlank()) {
                BasicText(
                    row.wordCountLabel,
                    style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 11.sp),
                )
            }
            if (!row.respondTimeLabel.isNullOrBlank()) {
                BasicText(
                    row.respondTimeLabel,
                    style = TextStyle(color = ComponentTokens.stoneBlue, fontSize = 11.sp),
                )
            }
        }
        BasicText(
            when {
                row.score > 0 -> "优"
                row.score < 0 -> "劣"
                else -> "·"
            },
            style = TextStyle(
                color = if (row.score > 0) ComponentTokens.brandGold
                else if (row.score < 0) ComponentTokens.stoneBlue
                else ComponentTokens.textTertiary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        if (row.current) {
            // 为什么换 brandGold：旧 EasternTokens.gold 是已废弃旧体系暖金，落文契约里当前源对勾统一走组件库品牌金；14sp 衬线与对勾分支原样保留。
            BasicText(
                "✓",
                style = TextStyle(color = ComponentTokens.brandGold, fontSize = 14.sp, fontFamily = InkFonts.composeFamily),
            )
        }
    }
}
