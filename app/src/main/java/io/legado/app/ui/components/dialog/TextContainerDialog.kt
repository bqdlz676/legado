package io.legado.app.ui.components.dialog

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens

/**
 * 通用文本容器弹窗（旧 `dialog_text_view` / `TextDialog` 重写）。
 *
 * 旧宿主行为对照：
 * - 三种渲染模式 MD / HTML / TEXT；正文可滚动、可选择；
 * - 搜索栏可开关：关键字高亮匹配计数，上一条 / 下一条切换；
 * - 目录章节（MD 分节）列表点选跳转；全屏编辑入口回传宿主跳转代码编辑页；
 * - 定时关闭角标与 Markwon / Glide 渲染链路归宿主注入，本组件只承载文本与交互槽。
 *
 * 形参纪律：只收文本快照与回调；不接 Markwon / Glide / Context / SP。
 */

/** 正文渲染模式（对齐旧 `TextDialog.Mode`）。 */
enum class TextContainerMode { MD, HTML, TEXT }

/** 目录分节快照。 */
data class TextContainerSectionUi(
    val id: Int,
    val title: String,
    val depth: Int,
)

/** 文本容器状态快照。 */
data class TextContainerState(
    val title: String,
    val content: String,
    val mode: TextContainerMode,
    val searchVisible: Boolean,
    val query: String,
    val matchCount: Int,
    val matchIndex: Int,
    val sections: List<TextContainerSectionUi>,
    val selectedSection: Int,
)

/**
 * @param onQueryChange 搜索关键字变更
 * @param onPrevMatch 上一条匹配
 * @param onNextMatch 下一条匹配
 * @param onSectionSelect 选择目录分节
 * @param onEditFull 全屏编辑
 * @param onDismiss 关闭弹窗
 */
@Composable
fun TextContainerDialog(
    state: TextContainerState,
    onQueryChange: (String) -> Unit,
    onPrevMatch: () -> Unit,
    onNextMatch: () -> Unit,
    onSectionSelect: (Int) -> Unit,
    onEditFull: () -> Unit,
    onDismiss: () -> Unit,
) {
    // 正文容器自带纵向滚动：关闭面板外壳滚动，避免同轴嵌套滚动在测量期抛无限高约束异常。
    DialogPanel(scrollable = false) {
        DialogHeader(title = state.title, onClose = onDismiss)

        if (state.searchVisible) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DialogTextField(
                    hint = "搜索正文",
                    value = state.query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                BasicText(
                    if (state.matchCount == 0) "0/0" else "${state.matchIndex + 1}/${state.matchCount}",
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 12.sp,
                    ),
                )
                DialogGhostButton("上一条", onClick = onPrevMatch)
                DialogGhostButton("下一条", onClick = onNextMatch)
            }
        }

        if (state.sections.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 56.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.sections.forEachIndexed { index, section ->
                    DialogGhostButton(
                        text = section.title,
                        onClick = { onSectionSelect(section.id) },
                        enabled = state.selectedSection != index,
                    )
                }
            }
        }

        BasicText(
            state.content,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = InkFonts.composeFamily,
                lineHeight = 24.sp,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 160.dp)
                .verticalScroll(rememberScrollState()),
        )

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            DialogGhostButton("全屏编辑", onClick = onEditFull)
            DialogGhostButton("关闭", onClick = onDismiss)
        }
    }
}
