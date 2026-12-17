package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-100 守卫：自定义分组弹窗与无障碍 / 权限计划两面板的裸
 * FontFamily.Serif / FontFamily.SansSerif 必须收口到 InkFonts 标题 / 正文 /
 * 无衬线槽位。纯 JVM 单测，不依赖 Android 框架、不做 Assume / Robolectric / mockk。
 */
class CustomGroupA11yFamilyGuardTest {

    private val sourceRoot: File by lazy {
        // 候选顺序兼容两种 cwd：CI 仓库根（app/src/main/java）、模块目录（src/main/java），并兜底 CI 绝对路径。
        sequenceOf(
            File("app/src/main/java"),
            File("src/main/java"),
            File("/home/runner/work/legado/legado/app/src/main/java"),
        ).first { it.isDirectory }
    }

    /** 读取源文件文本；helper 必须返回 String，禁止对 File 直接做 .contains。 */
    private fun readSource(relPath: String): String = File(sourceRoot, relPath).readText()

    @Test
    fun `dialog and permplan sheets resolve font family through InkFonts`() {
        val relPaths = listOf(
            "io/legado/app/ui/components/dialog/CustomGroupDialog.kt",
            "io/legado/app/ui/config/preview/A11yPermPlanSheets.kt",
        )
        relPaths.forEach { relPath ->
            val sourceFile = File(sourceRoot, relPath)
            assertTrue("source file missing: $relPath", sourceFile.isFile)
            val source = readSource(relPath)
            assertFalse("bare FontFamily.Serif remains in $relPath", source.contains("FontFamily.Serif"))
            assertFalse("bare FontFamily.SansSerif remains in $relPath", source.contains("FontFamily.SansSerif"))
            assertTrue("InkFonts slot not referenced in $relPath", source.contains("InkFonts."))
        }
    }
}
