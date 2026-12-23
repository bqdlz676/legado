package io.legado.app.ui.components.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens

/**
 * 正文编辑弹窗（对应旧 `dialog_content_edit.xml`）。
 *
 * 旧链路口径（ContentEditDialog.kt）：
 * - 顶栏标题“edit”；菜单含纯文本开关、复制等动作；
 * - 搜索栏（默认隐藏）：关键词输入框、上一个 / 下一个 / 关闭；正则开关、忽略大小写开关、命中计数；
 * - 正文多行编辑区；右侧纵向位置滑杆（max 10000）；加载指示器居中。
 *
 * 本组件只收纯展示状态与回调；查找匹配 / 落库归宿主，组件不碰 DAO / SP / Context。
 */
data class ContentEditMenuActionUi(
    val id: String,
    val label: String,
    val enabled: Boolean,
)

data class ContentEditState(
    val title: String,
    val content: String,
    val searchOpen: Boolean,
    val query: String,
    val regex: Boolean,
    val matchCase: Boolean,
    val countLabel: String,
    val prevEnabled: Boolean,
    val nextEnabled: Boolean,
    val positionProgress: Int,
    val loading: Boolean,
    val menuActions: List<ContentEditMenuActionUi>,
)

@Composable
fun ContentEditDialog(
    state: ContentEditState,
    onContentChange: (String) -> Unit,
    onQueryChange: (String) -> Unit,
    onRegexChange: (Boolean) -> Unit,
    onMatchCaseChange: (Boolean) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onCloseSearch: () -> Unit,
    onPositionChange: (Int) -> Unit,
    onAction: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    // 编辑正文自带纵向滚动：关闭面板外壳滚动，避免同轴嵌套滚动在测量期抛无限高约束异常。
    DialogPanel(scrollable = false) {
        DialogHeader(
            title = state.title,
            onClose = onDismiss,
            actionSlot = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.menuActions.forEach { action ->
                        DialogGhostButton(
                            text = action.label,
                            onClick = { onAction(action.id) },
                            enabled = action.enabled,
                        )
                    }
                }
            },
        )

        if (state.searchOpen) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DialogTextField(
                        hint = "Search",
                        value = state.query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    DialogIconButton(glyph = "▲", label = "prev", onClick = onPrev, enabled = state.prevEnabled)
                    DialogIconButton(glyph = "▼", label = "next", onClick = onNext, enabled = state.nextEnabled)
                    DialogIconButton(glyph = "✕", label = "close", onClick = onCloseSearch)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DialogCheckRow(
                        label = "Regex",
                        checked = state.regex,
                        onCheckedChange = onRegexChange,
                        modifier = Modifier.weight(1f),
                    )
                    DialogCheckRow(
                        label = "Match case",
                        checked = state.matchCase,
                        onCheckedChange = onMatchCaseChange,
                        modifier = Modifier.weight(1f),
                    )
                    BasicText(
                        state.countLabel,
                        style = TextStyle(
                            color = ComponentTokens.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = InkFonts.composeSansFamily,
                        ),
                    )
                }
            }
        }

        DialogTextField(
            hint = "",
            value = state.content,
            onValueChange = onContentChange,
            singleLine = false,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 160.dp)
                .verticalScroll(rememberScrollState()),
        )

        DialogSliderRow(
            title = "Text position",
            value = state.positionProgress,
            max = 10000,
            onValueChange = onPositionChange,
            valueLabel = "${state.positionProgress / 100}%",
        )
    }
}
