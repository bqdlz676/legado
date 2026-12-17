package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-83 守卫：主题列表两页的裸系统族（FontFamily.Serif / FontFamily.SansSerif）
 * 必须收口到 InkFonts 槽位，Compose 文本样式里不得再写系统族字面量。
 *
 * 纯 JVM 源文守卫：只读源码文本，不初始化 Android / Compose 运行时，无 android.* 依赖。
 */
class ThemeListFamilyGuardTest {

    @Test
    fun `theme list pages resolve families through InkFonts slots`() {
        targetFiles.forEach { relPath ->
            val source = sourceText(relPath)

            // 裸系统族不得再出现在目标页源码里（含标题/正文/注音各槽位落点）。
            assertFalse("$relPath 残留 FontFamily.Serif", source.contains("FontFamily.Serif"))
            assertFalse("$relPath 残留 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))

            // 槽位引用必须落地：取用侧走 InkFonts 对应 getter，不回退系统族字面量。
            assertTrue("$relPath 未引用 InkFonts 槽位", source.contains("InkFonts."))
        }
    }

    /** 按相对 sourceRoot 的路径读取源码；先断言文件存在，返回文本而非 File，禁止对 File 直接 contains。 */
    private fun sourceText(relPath: String): String {
        val file = File(sourceRoot, relPath)
        assertTrue("源码文件缺失: $relPath", file.isFile)
        return file.readText()
    }

    // 兼容两类运行目录：本地 cwd 在 app/ 下命中 src/main/java；CI cwd 在仓库根（/home/runner/work/legado/legado）命中 app/src/main/java。
    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        val targetFiles = listOf(
            "io/legado/app/ui/config/ThemeListDialog.kt",
            "io/legado/app/ui/config/themelist/ThemeListSheet.kt",
        )
    }
}
