package io.legado.app.ui.book.read.config

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 朗读面板可访问性契约：旧 View 链（ivPlayPause contentDescription / TooltipCompat）已随
 * Compose 面板退役；播放 / 暂停文案由宿主按播放态传入面板，主控钮在 Compose 层补
 * [Role.Button] 读屏角色。
 */
class ReadAloudAccessibilityTest {

    @Test
    fun `play pause exposes dynamic labels and button role`() {
        val dialog = projectFile(
            "src/main/java/io/legado/app/ui/book/read/config/ReadAloudDialog.kt"
        ).readText()
        val panel = projectFile(
            "src/main/java/io/legado/app/ui/book/read/config/ReadAloudPanel.kt"
        ).readText()

        // 播放 / 暂停两套文案仍由宿主按态回填（旧 R.string.audio_play / R.string.pause 槽位保留）。
        assertTrue(dialog.contains("R.string.audio_play"))
        assertTrue(dialog.contains("R.string.pause"))
        // 主控钮在 Compose 语义层声明 Button 角色，读屏可识别为可点按钮。
        assertTrue(panel.contains("Role.Button"))
        assertTrue(panel.contains("onPlayPause"))
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}
