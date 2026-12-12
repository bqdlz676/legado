package io.legado.app.ui.components.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.DialogFooter
import io.legado.app.ui.components.DialogHeader
import io.legado.app.ui.components.DialogPanel
import io.legado.app.ui.components.DialogTextField

/**
 * 多字段文本编辑弹窗（对应旧 `dialog_multiple_edit_text.xml`）。
 *
 * 旧链路口径：两个输入槽（edit_1 / edit_2，第二槽默认隐藏），各带独立 hint 与可选后缀；
 * 两个宿主分别为「章节来源字数过滤 最小 / 最大值」与「辅助按键 key / value」。
 * 输入校验（非空 / 数值区间）归宿主，本组件只回传逐槽文案。
 *
 * 形参只收纯展示状态与回调 lambda；不持 Context / VM / SP / DAO / 位图。
 */

/** 单个输入槽快照。 */
data class MultipleEditFieldUi(
    val hint: String,
    val value: String,
    val suffix: String? = null,
    val numeric: Boolean = false,
)

/** 弹窗快照：fields 顺序即旧 layout_1 / layout_2 顺序；空列表渲染空面板兜底。 */
data class MultipleEditTextState(
    val title: String?,
    val fields: List<MultipleEditFieldUi>,
)

/**
 * @param state 弹窗快照。
 * @param onFieldChange 某槽文案变化时回传槽位与新文案。
 * @param onCancel 取消关闭。
 * @param onOk 确认提交（校验与落库由宿主完成）。
 */
@Composable
fun MultipleEditTextPanel(
    state: MultipleEditTextState,
    onFieldChange: (Int, String) -> Unit,
    onCancel: () -> Unit,
    onOk: () -> Unit,
) {
    DialogPanel {
        if (!state.title.isNullOrBlank()) {
            DialogHeader(title = state.title)
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            state.fields.forEachIndexed { index, field ->
                DialogTextField(
                    hint = field.hint,
                    value = field.value,
                    onValueChange = { onFieldChange(index, it) },
                    singleLine = true,
                    monospace = field.numeric,
                )
            }
        }

        DialogFooter(
            primaryLabel = "OK",
            onPrimary = onOk,
            secondaryLabel = "Cancel",
            onSecondary = onCancel,
        )
    }
}
