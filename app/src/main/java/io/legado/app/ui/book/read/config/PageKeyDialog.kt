package io.legado.app.ui.book.read.config

import android.content.Context
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import io.legado.app.constant.PreferKey
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefString
import io.legado.app.utils.setLayout

/**
 * 翻页键自定义弹窗（旧 `dialog_page_key.xml` / `DialogPageKeyBinding` 链已替换为 Compose [PageKeyPanel]）。
 *
 * 对外口径逐字保留：[PageKeyDialog] (context) 构造、`.show()`；上一页 / 下一页按键初值取偏好
 * [PreferKey.prevKeys] / [PreferKey.nextKeys]，恢复清空两槽，确定写回偏好。按键解析、SP 读写归宿主；
 * 组合层不持 ViewModel / DAO / 位图。
 */
class PageKeyDialog(context: Context) : android.app.Dialog(context) {

    private var prev by mutableStateOf(context.getPrefString(PreferKey.prevKeys).orEmpty())
    private var next by mutableStateOf(context.getPrefString(PreferKey.nextKeys).orEmpty())

    init {
        setLayout(0.9f, ViewGroup.LayoutParams.WRAP_CONTENT)
        setContentView(
            ComposeView(context).apply {
                setContent {
                    PageKeyPanel(
                        state = PageKeyState(prev = prev, next = next),
                        onPrevChange = { prev = it },
                        onNextChange = { next = it },
                        onReset = {
                            prev = ""
                            next = ""
                        },
                        onCancel = { dismiss() },
                        onOk = {
                            context.putPrefString(PreferKey.prevKeys, prev)
                            context.putPrefString(PreferKey.nextKeys, next)
                            dismiss()
                        },
                    )
                }
            },
        )
    }
}
