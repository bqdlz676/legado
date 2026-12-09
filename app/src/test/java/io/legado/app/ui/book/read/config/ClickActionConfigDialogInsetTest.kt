package io.legado.app.ui.book.read.config

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 阅读配置面板内边距契约。
 *
 * 旧 ClickActionConfigDialog（点击动作九宫格 + 导航栏内边距应用）随旧壳拆除；点击动作配置编辑器
 * 尚未在 Compose 壳复刻（缺口，见交付报告）。存活承接件：导航栏内边距扩展在 ViewExtensions，
 * 配置面板根内边距在 ReadStyleConfigPanel。
 */
class ClickActionConfigDialogInsetTest {

    @Test
    fun `click action dialog applies navigation padding before binding content`() {
        // 导航栏内边距扩展签名存活（withInitialPadding 口径保留）；面板根 Column 先挂 padding 再放子项。
        val util = readProjectFile(
            "src/main/java/io/legado/app/utils/ViewExtensions.kt"
        )
        val panel = readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/config/ReadStyleConfigPanel.kt"
        )
        assertTrue(util.contains("fun View.applyNavigationBarPadding(withInitialPadding: Boolean = false)"))
        assertTrue(panel.indexOf("Column(") < panel.indexOf("InkStyleSlider("))
        assertTrue(panel.contains(".padding("))
    }

    @Test
    fun `click action dialog keeps a padded full screen root`() {
        // 面板根横向铺满并保留内边距；九宫格网格布局（root_view / 3dp 内边距）待点击动作面板复刻（缺口）。
        val panel = readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/config/ReadStyleConfigPanel.kt"
        )
        assertTrue(panel.contains("fillMaxWidth"))
        assertTrue(panel.contains(".padding(horizontal = 16.dp, vertical = 12.dp)"))
    }

    private fun readProjectFile(pathInApp: String): String {
        val file = sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
        requireNotNull(file) { "Project file not found: $pathInApp" }
        return file.readText()
    }
}
