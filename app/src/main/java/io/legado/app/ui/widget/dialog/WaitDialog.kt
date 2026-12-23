package io.legado.app.ui.widget.dialog

import android.app.Dialog
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import io.legado.app.R
import io.legado.app.ui.components.dialog.WaitOverlay

/**
 * 等待遮罩（旧 `dialog_wait.xml` / `DialogWaitBinding` 链已替换为 Compose [WaitOverlay]）。
 *
 * 对外口径逐字保留：[WaitDialog] (context) 构造、[setText] 两个重载、`setCanceledOnTouchOutside(false)`、
 * 程序化 `dismiss()`；旧链路上没有任何可点交互，回调行为保持为空。
 * 状态桥：提示文案提升为 Compose 状态，`setText` 在 show 前后调用都能触发重组；
 * 默认文案沿用旧 XML 的 `@string/loading`。
 */
@Suppress("unused")
class WaitDialog(context: Context) : Dialog(context) {

    private val messageState = mutableStateOf(context.getString(R.string.loading))

    init {
        setCanceledOnTouchOutside(false)
        setContentView(
            ComposeView(context).apply {
                setContent {
                    val message by messageState
                    WaitOverlay(message = message)
                }
            }
        )
    }

    fun setText(text: String): WaitDialog {
        messageState.value = text
        return this
    }

    fun setText(res: Int): WaitDialog {
        messageState.value = context.getString(res)
        return this
    }

}
