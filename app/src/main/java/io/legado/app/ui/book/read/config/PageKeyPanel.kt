package io.legado.app.ui.book.read.config

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.dialog.DialogFooter
import io.legado.app.ui.components.dialog.DialogHeader
import io.legado.app.ui.components.dialog.DialogPanel
import io.legado.app.ui.components.dialog.DialogTextField

/**
 * 翻页键自定义面板（对应旧 `dialog_page_key.xml`）。
 *
 * 旧链路口径（PageKeyDialog.kt）：上一页 / 下一页按键各一行文本；恢复清空两槽；确定写回
 * 按键偏好。按键解析、SP 读写归宿主。
 *
 * 本组件只收纯展示状态与回调 lambda，不持 Context / VM / SP / DAO / 位图。
 */

/** 面板快照。 */
data class PageKeyState(
    val prev: String,
    val next: String,
)

/**
 * @param state 面板快照。
 * @param onPrevChange 上一页按键变化。
 * @param onNextChange 下一页按键变化。
 * @param onReset 恢复默认（清空两槽）。
 * @param onCancel 取消关闭。
 * @param onOk 确认提交。
 */
@Composable
fun PageKeyPanel(
    state: PageKeyState,
    onPrevChange: (String) -> Unit,
    onNextChange: (String) -> Unit,
    onReset: () -> Unit,
    onCancel: () -> Unit,
    onOk: () -> Unit,
) {
    DialogPanel {
        DialogHeader(title = "Custom page key")

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DialogTextField(
                hint = "Previous page key",
                value = state.prev,
                onValueChange = onPrevChange,
                singleLine = true,
                monospace = true,
            )
            DialogTextField(
                hint = "Next page key",
                value = state.next,
                onValueChange = onNextChange,
                singleLine = true,
                monospace = true,
            )
        }

        DialogFooter(
            primaryLabel = "OK",
            onPrimary = onOk,
            secondaryLabel = "Cancel",
            onSecondary = onCancel,
            dangerLabel = "Reset",
            onDanger = onReset,
        )
    }
}
