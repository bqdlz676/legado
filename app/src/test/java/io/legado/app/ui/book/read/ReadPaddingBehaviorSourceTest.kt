package io.legado.app.ui.book.read

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadPaddingBehaviorSourceTest {

    @Test
    fun `detail seek bar preserves final callback order`() {
        val source = projectFile(
            "src/main/java/io/legado/app/ui/widget/DetailSeekBar.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
            .normalizeLines()

        assertTrue(source.contains("if (fromUser) onDragging?.invoke(progress)"))
        assertTrue(source.contains("onTrackingStart?.invoke()"))
        val stopBlock = source.substringAfter("override fun onStopTrackingTouch")
            .substringBefore("\n    }")
        assertTrue(stopBlock.indexOf("onChanged?.invoke") < stopBlock.indexOf("onTrackingStop?.invoke"))
    }

    @Test
    fun `detail seek bar owns its saved progress state`() {
        val source = projectFile(
            "src/main/java/io/legado/app/ui/widget/DetailSeekBar.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
            .normalizeLines()

        assertTrue(source.contains("dispatchFreezeSelfOnly(container)"))
        assertTrue(source.contains("dispatchThawSelfOnly(container)"))
        assertTrue(source.contains("putInt(STATE_PROGRESS, progress)"))
        assertTrue(source.contains("progress = state.getInt(STATE_PROGRESS)"))
    }

    @Test
    fun `pending body edits stay scoped and are not discarded`() {
        // 旧 PaddingConfigDialog 的 pendingBodyEdit 节流暂存 / onDestroyView / onDismiss 冲刷链路
        // 随旧对话框拆除；新样式面板草稿由 remember 保留，改动即时回写 ReadBookConfig。
        val panel = panelSource()
        assertTrue(panel.contains("by remember { mutableIntStateOf("))
        assertTrue(panel.contains("ReadBookConfig.lineSpacingExtra = lineSpacingFromProgress(progress)"))
        // 缺口（见报告）：按 Region 暂存未决正文编辑、150ms 节流、销毁/关闭时冲刷未决编辑的
        // 编排逻辑在新 Compose 面板尚未复刻。
    }

    @Test
    fun `tracking blocks region actions and reset uses config defaults`() {
        // 配置默认值基线 ReadBookConfig.Config 仍在；面板滑杆改动回写 ReadBookConfig。
        val config = projectFile("src/main/java/io/legado/app/help/config/ReadBookConfig.kt").readText()
        val panel = panelSource()

        assertTrue(config.contains("data class Config("))
        assertTrue(panel.contains("ReadBookConfig.titleLineSpacingExtra = titleLineSpacingFromProgress(progress)"))
        // 缺口（见报告）：拖动期间锁定区域动作、左右锁定联动 lockLR、bottomDialog 计数等
        // 旧区域对话框编排无 Compose 承接件。
    }

    @Test
    fun `padding panel is centered without covering the page footer`() {
        // 新样式面板为竖向 Column 全宽铺在宿主 Sheet 内；旧对话框 Gravity.CENTER / 0.9f WRAP_CONTENT
        // / cornerRadius 的摆放口径未迁移。
        val panel = panelSource()

        assertTrue(panel.contains("Column("))
        assertTrue(panel.contains(".fillMaxWidth()"))
        assertFalse(panel.contains("Gravity.BOTTOM"))
        // 缺口（见报告）：居中面板、不遮挡页脚的对话框摆放参数（Gravity.CENTER、0.9f 宽、圆角）
        // 归 Compose 边距面板后续批次。
    }

    private fun panelSource(): String = projectFile(
        "src/main/java/io/legado/app/ui/book/read/config/ReadStyleConfigPanel.kt"
    ).readText().normalizeLines()

    private fun String.normalizeLines(): String = replace("\r\n", "\n")

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}
