package io.legado.app.ui.widget.dialog

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.fragment.app.DialogFragment
import io.legado.app.R
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolTextField
import io.legado.app.ui.components.ToolTopBar

/**
 * 变量编辑弹窗（C7 贴皮迁移：旧 XML 布局 / 视图绑定 / 旧工具栏 / 旧编辑框已移除，
 * 改为 ComposeView 宿主 + Compose 自绘表单；颜色只取 [ComponentTokens]）。
 *
 * 对外契约不变：二级构造 `(title, key, variable, comment)`、[Callback.setVariable] 回调签名、
 * 父 Fragment / Activity 回查口径原样保留，调用方无需改动。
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

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val args = arguments
        if (args == null) {
            dismissAllowingStateLoss()
            return ComposeView(requireContext())
        }
        return ComposeView(requireContext()).apply {
            setContent {
                VariableDialogContent(
                    title = args.getString("title").orEmpty(),
                    initialVariable = args.getString("variable"),
                    comment = args.getString("comment").orEmpty(),
                    onSave = { value ->
                        callback?.setVariable(args.getString("key").orEmpty(), value)
                        dismissAllowingStateLoss()
                    },
                    onDismiss = { dismissAllowingStateLoss() },
                )
            }
        }
    }

    @Composable
    private fun VariableDialogContent(
        title: String,
        initialVariable: String?,
        comment: String,
        onSave: (String?) -> Unit,
        onDismiss: () -> Unit,
    ) {
        var variable by remember { mutableStateOf(initialVariable.orEmpty()) }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.Top,
        ) {
            ToolTopBar(
                title = title,
                onBack = onDismiss,
                actions = listOf(
                    ToolAction(
                        label = stringRes(R.string.action_save),
                        onClick = { onSave(variable) },
                    ),
                ),
            )
            // 旧工具条底边距 3dp 原样保留。
            Spacer(Modifier.height(3.dp))
            ToolTextField(
                label = "variable",
                value = variable,
                onChange = { variable = it },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            // 旧注释区：上 6dp / 下 12dp，内容左右 16dp 内边距。
            Column(
                modifier = Modifier
                    .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp),
            ) {
                BasicText(
                    text = stringRes(R.string.variable_comment),
                    style = TextStyle(
                        color = ComponentTokens.stoneBlue,
                        fontSize = 13.sp13(),
                    ),
                )
                BasicText(
                    text = comment,
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 13.sp13(),
                    ),
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
    }

    interface Callback {

        fun setVariable(key: String, variable: String?)

    }

    @Composable
    private fun stringRes(id: Int): String = androidx.compose.ui.res.stringResource(id)

    private fun Int.sp13() = androidx.compose.ui.unit.TextUnit(
        this.toFloat(),
        androidx.compose.ui.unit.TextUnitType.Sp,
    )

}
