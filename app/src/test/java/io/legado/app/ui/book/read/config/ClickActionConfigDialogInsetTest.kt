package io.legado.app.ui.book.read.config

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 点击区域动作配置弹窗契约（旧 ViewBinding / `DialogClickActionConfigBinding`
 * 链已由 Compose [io.legado.app.ui.components.dialog.ClickActionConfigDialog] 承接）。
 *
 * 旧布局契约对照（本测试原断言旧 XML）：
 * - 宿主先挂导航栏内边距再绑内容；
 * - 根横向铺满；九宫格区域等宽排列；每格点选回传所属区域。
 *
 * 本批断言改指新 Compose 组件状态快照 / 网格排布与宿主 ComposeView 桥接，不再解析旧布局。
 */
class ClickActionConfigDialogInsetTest {

    @Test
    fun `dialog host applies navigation bar padding before composing content`() {
        val host = readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/config/ClickActionConfigDialog.kt"
        )

        // 导航栏内边距扩展在 ComposeView 上先挂，再 setContent 组合内容。
        val paddingCall = "applyNavigationBarPadding(withInitialPadding = true)"
        assertTrue(host.contains("import io.legado.app.utils.applyNavigationBarPadding"))
        assertTrue(host.contains(paddingCall))
        assertTrue(host.indexOf(paddingCall) < host.indexOf("setContent {"))
    }

    @Test
    fun `action cells form a three column grid with per-region click callback`() {
        val component = readProjectFile(
            "src/main/java/io/legado/app/ui/components/dialog/ClickActionConfigDialog.kt"
        )

        // 状态快照：标题 + 九宫格单元格（区域键 + 动作文案）。
        assertTrue(component.contains("data class ClickActionState("))
        assertTrue(component.contains("val title: String"))
        assertTrue(component.contains("val cells: List<ActionCellUi>"))
        assertTrue(component.contains("data class ActionCellUi("))
        assertTrue(component.contains("val regionKey: String"))
        assertTrue(component.contains("val label: String"))

        // 三列网格：单元格按 3 切行；行内等宽 weight，行内间距 10dp，根横向铺满。
        assertTrue(component.contains("state.cells.chunked(3)"))
        assertTrue(component.contains("Modifier.fillMaxWidth()"))
        assertTrue(component.contains("Arrangement.spacedBy(10.dp)"))
        assertTrue(component.contains("modifier = Modifier.weight(1f)"))

        // 点格回传区域键；关闭回调 onClose。
        assertTrue(component.contains("onCellClick(cell.regionKey)"))
        assertTrue(component.contains("onClose = onClose"))
    }

    private fun readProjectFile(pathInApp: String): String {
        val file = sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
        requireNotNull(file) { "Project file not found: $pathInApp" }
        return file.readText()
    }
}
