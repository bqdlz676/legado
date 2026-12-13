package io.legado.app.ui.widget.dialog

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 变量设置弹窗契约（旧 ViewBinding / `DialogVariableBinding` 链已由 Compose
 * [io.legado.app.ui.components.dialog.VariableDialog] 承接）。
 *
 * 旧布局契约对照（本测试原断言旧 XML）：
 * - 变量输入框占位 `variable`；键名只读，随标签展示；
 * - 注释文案非空才渲染；
 * - 头部标题来自入参；保存回传键名 + 变量值，关闭即退出。
 *
 * 本批断言改指新 Compose 组件形参 / 状态快照与宿主 DialogFragment 桥接，不再解析旧布局。
 */
class VariableDialogLayoutTest {

    @Test
    fun `variable field keeps key label and comment renders only when non-blank`() {
        val component = readProjectFile(
            "src/main/java/io/legado/app/ui/components/dialog/VariableDialog.kt"
        )

        // 状态快照四字段：标题 / 键 / 变量值 / 注释，与旧 arguments 口径一致。
        assertTrue(component.contains("data class VariableState("))
        assertTrue(component.contains("val title: String"))
        assertTrue(component.contains("val key: String"))
        assertTrue(component.contains("val variable: String"))
        assertTrue(component.contains("val comment: String"))

        // 变量输入：占位 `variable`；标签内嵌只读键名；变量值上行 onVariableChange。
        assertTrue(component.contains("hint = \"variable\""))
        // 转义 `$`：断言串需逐字匹配生产源码里的 "${state.key}" 模板；
        // 不转义会被 Kotlin 当成本测试作用域内的 state 插值（Unresolved reference 'state'）。
        assertTrue(component.contains("label = \"变量（键：\${state.key}）\""))
        assertTrue(component.contains("value = state.variable"))
        assertTrue(component.contains("onValueChange = onVariableChange"))
        assertTrue(component.contains("singleLine = true"))

        // 注释非空才渲染；空注释不占槽（旧链同样按 comment 内容显隐）。
        assertTrue(component.contains("if (state.comment.isNotBlank())"))
        assertTrue(component.contains("state.comment"))

        // 头部标题来自状态；关闭 = onDismiss，保存 = onSave。
        assertTrue(component.contains("DialogHeader(title = state.title, onClose = onDismiss)"))
        assertTrue(component.contains("DialogGhostButton(\"关闭\", onClick = onDismiss)"))
        assertTrue(component.contains("DialogPrimaryButton(\"保存\", onClick = onSave)"))
    }

    @Test
    fun `host bridge reads arguments and forwards save callback with key and variable`() {
        val host = readProjectFile(
            "src/main/java/io/legado/app/ui/widget/dialog/VariableDialog.kt"
        )

        // 构造 / arguments 键口径不变：title / key / variable / comment。
        assertTrue(host.contains("arguments.getString(\"title\")"))
        assertTrue(host.contains("arguments.getString(\"key\")"))
        assertTrue(host.contains("arguments.getString(\"variable\")"))
        assertTrue(host.contains("arguments.getString(\"comment\")"))

        // 保存回传键名 + 变量值后关闭；关闭回调直接退出。
        assertTrue(host.contains("callback?.setVariable(key, variable)"))
        assertTrue(host.contains("dismissAllowingStateLoss()"))
    }

    private fun readProjectFile(pathInApp: String): String {
        val file = sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
        requireNotNull(file) { "Project file not found: $pathInApp" }
        return file.readText()
    }
}
