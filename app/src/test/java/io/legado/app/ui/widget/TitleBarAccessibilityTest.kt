package io.legado.app.ui.widget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TitleBarAccessibilityTest {

    @Test
    fun `back navigation uses the localized app label`() {
        val titleBar = projectFile(
            "src/main/java/io/legado/app/ui/widget/TitleBar.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(titleBar.contains("?: context.getText(R.string.back)"))
        assertTrue(
            titleBar.contains(
                "setHomeActionContentDescription(navigationDescription)"
            )
        )

        val changeSourceNavigation = projectFile(
            "src/main/java/io/legado/app/ui/book/changesource/ChangeBookSourceDialog.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
            .substringAfter("private fun initNavigationView()")
            .substringBefore("\n    private fun")
        assertTrue(changeSourceNavigation.contains("R.string.back"))
        assertFalse(changeSourceNavigation.contains("abc_action_bar_up_description"))

        // 旧 ReviewDetailDialog 拆除；书评详情关闭按钮的导航文案待 Compose 半屏复刻（缺口）。
        // 存活承接件：close 字符串资源；Compose 面板经 onDismiss + BackHandler 走关闭路由（InkMoreMenuSheet）。
        val closeResource = projectFile(
            "src/main/res/values/strings.xml"
        ).readText()
        val sheet = projectFile(
            "src/main/java/io/legado/app/ui/book/read/ink/InkMoreMenuSheet.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(closeResource.contains("<string name=\"close\">Close</string>"))
        assertTrue(sheet.contains("onDismiss: () -> Unit"))
        assertTrue(sheet.contains("BackHandler(enabled = visible) { onDismiss() }"))
    }

    private fun projectFile(path: String): File {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        val appDir = generateSequence(File(userDir)) { it.parentFile }
            .map { File(it, "app") }
            .first(File::isDirectory)
        return File(appDir, path)
    }
}
