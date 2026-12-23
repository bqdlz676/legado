package io.legado.app.ui.widget.dialog

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.DialogFragment
import io.legado.app.ui.components.dialog.VariableState
import io.legado.app.utils.setLayout

/**
 * 变量设置弹窗（旧 `dialog_variable.xml` / `DialogVariableBinding` 链已替换为 Compose
 * [VariableDialog]）。
 *
 * 对外口径保留：`title, key, variable, comment` 构造与 arguments 键不变；
 * [Callback.setVariable] 回调签名、保存后关闭时机不变；键名 / 注释只读展示，变量值可编辑。
 * 说明：旧嵌套 VM 仅把 Bundle 字符串搬到 IO 线程再回灌视图，Bundle 在显示前已挂载，
 * 新链路直接读 arguments，展示值与旧链路一致；未保留该空转 VM。
 */
class VariableDialog() : DialogFragment() {

    constructor(title: String, key: String, variable: String?, comment: String) : this() {
        arguments = Bundle().apply {
            putString("title", title)
            putString("key", key)
            putString("variable", variable)
            putString("comment", comment)
        }
    }

    private val callback get() = (parentFragment as? Callback) ?: (activity as? Callback)

    override fun onStart() {
        super.onStart()
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val arguments = arguments ?: run {
            dismiss()
            return ComposeView(requireContext())
        }
        val title = arguments.getString("title").orEmpty()
        val key = arguments.getString("key").orEmpty()
        val initialVariable = arguments.getString("variable")
        val comment = arguments.getString("comment").orEmpty()

        return ComposeView(requireContext()).apply {
            setContent {
                var variable by remember { mutableStateOf(initialVariable) }

                io.legado.app.ui.components.dialog.VariableDialog(
                    state = VariableState(
                        title = title,
                        key = key,
                        variable = variable.orEmpty(),
                        comment = comment,
                    ),
                    onVariableChange = { variable = it },
                    onSave = {
                        callback?.setVariable(key, variable)
                        dismissAllowingStateLoss()
                    },
                    onDismiss = { dismissAllowingStateLoss() },
                )
            }
        }
    }

    interface Callback {

        fun setVariable(key: String, variable: String?)

    }

}
