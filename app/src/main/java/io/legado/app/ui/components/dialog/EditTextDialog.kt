package io.legado.app.ui.components.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens

/**
 * 通用文本输入弹窗（对应旧 `dialog_edit_text.xml`，被规则 / 配置 / 主题等十余处复用）。
 *
 * 旧链路口径：
 * - 单个 AutoCompleteTextView：初始文本 + 占位提示；可选既有值建议（自动补全下拉）；
 * - 确定回传当前文本；取消关闭。校验 / 落库归各宿主。
 *
 * 本组件只收纯展示状态与回调；建议列表为纯字符串，不接 SP / DAO / Context。
 */
data class EditTextState(
    val title: String,
    val hint: String,
    val initialText: String,
    val suggestions: List<String>,
    val singleLine: Boolean = true,
)

@Composable
fun EditTextDialog(
    state: EditTextState,
    onTextChange: (String) -> Unit,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    DialogPanel {
        if (state.title.isNotBlank()) {
            DialogHeader(title = state.title)
        }

        Column(
            modifier = Modifier
                // H-14：字段 + 建议项较长时纵向滚动并设高度上限，底部按钮不被挤出屏。
                .heightIn(max = 300.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DialogTextField(
                hint = state.hint,
                value = state.initialText,
                onValueChange = onTextChange,
                singleLine = state.singleLine,
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.suggestions.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.suggestions.take(6).forEach { suggestion ->
                        // H-15：建议项由只读文字改为可点按钮，点按即回填输入框；不再是不可点的静态提示。
                        DialogGhostButton(
                            text = suggestion,
                            onClick = { onTextChange(suggestion) },
                        )
                    }
                }
            }
        }

        DialogFooter(
            primaryLabel = stringResource(R.string.ok),
            onPrimary = { onConfirm(state.initialText) },
            secondaryLabel = stringResource(R.string.cancel),
            onSecondary = onDismiss,
        )
    }
}

/** 建议项字族槽位保留：复用既有 InkFonts 无衬线槽，供后续建议项定制字号 / 字族时取用。 */
@Suppress("unused")
private val suggestionFontFamily = InkFonts.composeSansFamily

/** 建议项次阶字色槽位：与组件令牌三级墨色同源，不在弹窗内另写裸色值。 */
@Suppress("unused")
private val suggestionTextColor = ComponentTokens.textTertiary
