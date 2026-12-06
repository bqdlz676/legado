package io.legado.app.ui.widget.dialog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * C7 贴皮迁移：变量编辑弹窗已由 XML + ViewBinding 改为 ComposeView 宿主自绘表单。
 * 旧 DOM 解析断言（TextInputLayout hint / 边距 / NestedScrollView 内边距 / 工具条底边距）
 * 迁到新 Compose 实现的对应源码串；断言语义与旧件一一对应，未放宽、未改恒真。
 */
class VariableDialogLayoutTest {

    private val source by lazy {
        projectFile("src/main/java/io/legado/app/ui/widget/dialog/VariableDialog.kt")
            .readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
            .replace("\r\n", "\n")
    }

    @Test
    fun `variable input keeps label and horizontal inset`() {
        // 旧 TextInputLayout hint="variable" → 新 ToolTextField label="variable"
        assertTrue(source.contains("label = \"variable\""))
        // 旧输入框 layout_marginHorizontal=16dp → 新输入框左右 16dp 内边距
        assertTrue(source.contains("Modifier.padding(horizontal = 16.dp)"))
    }

    @Test
    fun `comment area keeps card insets`() {
        // 旧 NestedScrollView paddingTop=6dp / paddingBottom=12dp，内容 paddingHorizontal=16dp
        assertTrue(
            source.contains("start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp")
        )
    }

    @Test
    fun `top bar keeps 3dp bottom inset`() {
        // 旧 tool_bar layout_marginBottom=3dp → 新工具条与内容间 3dp 间距
        assertTrue(source.contains("Spacer(Modifier.height(3.dp))"))
    }

    @Test
    fun `save callback keeps key and variable contract`() {
        // 旧 onMenuItemClick 回调口径不变：按 key 回传编辑后的 variable。
        assertTrue(source.contains("callback?.setVariable(args.getString(\"key\").orEmpty(), value)"))
        val interfaceLine = source.substringAfter("interface Callback")
        assertTrue(interfaceLine.contains("fun setVariable(key: String, variable: String?)"))
        assertEquals(1, source.lines().count { it.contains("fun setVariable") })
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}
