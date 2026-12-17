package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-108 字体族收口守卫：
 * FileManageScreen.kt / SettingControls.kt 内裸 FontFamily.Serif / SansSerif 必须全部收口到
 * InkFonts 槽位（composeTitleFamily / composeFamily / composeSansFamily），不得再出现系统族字面量。
 * 纯 JVM：只读源码文本，不触系统框架、不假设运行时上下文。
 */
class FileManageSettingControlsFamilyGuardTest {

    private val sourceRoot: File by lazy {
        // 兼容模块目录直跑（src/main/java）与 CI 仓根 cwd（app/src/main/java，如 /home/runner/work/legado/legado）。
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    @Test
    fun `file manage and setting controls route bare serif sans to ink font slots`() {
        targets.forEach { relPath ->
            val file = File(sourceRoot, relPath)
            assertTrue("missing source file $relPath", file.isFile)
            val source = readSource(file)
            assertTrue("missing InkFonts reference in $relPath", source.contains("InkFonts."))
            assertFalse("bare FontFamily.Serif remains in $relPath", source.contains("FontFamily.Serif"))
            assertFalse("bare FontFamily.SansSerif remains in $relPath", source.contains("FontFamily.SansSerif"))
        }
    }

    /** 源码文本读取 helper：返回 String；包含判断只对字符串做，不对 File 直接 .contains。 */
    private fun readSource(file: File): String = file.readText()

    private companion object {
        val targets = listOf(
            "io/legado/app/ui/file/FileManageScreen.kt",
            "io/legado/app/ui/config/settings/SettingControls.kt",
        )
    }
}
