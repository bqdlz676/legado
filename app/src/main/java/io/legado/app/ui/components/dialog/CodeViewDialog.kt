package io.legado.app.ui.components.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 代码查看 / 编辑弹窗（对应旧 `dialog_code_view.xml`）。
 *
 * 旧链路口径（CodeDialog.kt）：
 * - 顶栏标题“code view / code edit”；菜单含搜索、保存、替换规则、生效替换、手动替换规则、全屏编辑；
 * - “展示替换后源码”勾选框（有可替换源码时才可见）；
 * - 代码区等宽字体、多行滚动，语法图案由宿主侧旧 View 体系挂载；
 * - 右侧纵向位置滑杆（max 10000），拖动回滚代码区。
 *
 * 本组件只收纯展示状态与回调；菜单动作以 id 上抛，由宿主分发到 VM / 路由；不接 Context / DAO。
 */
data class CodeMenuActionUi(
    val id: String,
    val label: String,
    val enabled: Boolean,
)

data class CodeViewState(
    val title: String,
    val code: String,
    val readOnly: Boolean,
    val previewVisible: Boolean,
    val previewChecked: Boolean,
    val positionProgress: Int,
    val menuActions: List<CodeMenuActionUi>,
)

@Composable
fun CodeViewDialog(
    state: CodeViewState,
    onPositionChange: (Int) -> Unit,
    onPreviewToggle: (Boolean) -> Unit,
    onCodeChange: (String) -> Unit,
    onAction: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    // 代码正文自带纵向滚动：关闭面板外壳滚动，避免同轴嵌套滚动在测量期抛无限高约束异常。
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

        if (state.previewVisible) {
            DialogCheckRow(
                label = "Show replaced source",
                checked = state.previewChecked,
                onCheckedChange = onPreviewToggle,
            )
        }

        DialogTextField(
            hint = "",
            value = state.code,
            onValueChange = onCodeChange,
            singleLine = false,
            monospace = true,
            enabled = !state.readOnly,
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
