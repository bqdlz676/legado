package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-138 守卫：PreviewSheets.kt 内裸 FontFamily.Serif / SansSerif 已收口到
 * InkFonts 槽位（composeFamily / composeTitleFamily / composeSansFamily），组件内不再内联平台族字面量。
 *
 * 纯 JVM 单测：仅 junit + java.io.File，不引 android.* / Assume / robolectric / mockk。
 * sourceRoot 同时兼容模块目录 cwd（src/main/java）与 CI 仓库根 cwd（app/src/main/java，
 * 即 /home/runner/work/legado/legado）；relPath 相对 sourceRoot 书写，不带 app/src/main/java/ 前缀以免翻倍。
 * 注意：sourceRoot 必须声明在所有引用它的属性之前（109 曾因声明在后翻
 * Variable 'sourceRoot' must be initialized 编译红）。
 */
class PreviewSheetsFamilyGuardTest {

    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    private val targetFile: File = File(sourceRoot, SOURCE_REL)

    @Test
    fun `preview sheets contain no bare Serif or SansSerif family literal`() {
        val source = readSource(targetFile)
        assertFalse("不得内联 FontFamily.Serif：$SOURCE_REL", source.contains("FontFamily.Serif"))
        assertFalse("不得内联 FontFamily.SansSerif：$SOURCE_REL", source.contains("FontFamily.SansSerif"))
    }

    @Test
    fun `preview sheets resolve family via InkFonts`() {
        val source = readSource(targetFile)
        assertTrue("必须引用 InkFonts 取族：$SOURCE_REL", source.contains("InkFonts."))
    }

    /** 读取源码文本：helper 返回 String，严禁对 File 直接 .contains。 */
    private fun readSource(file: File): String {
        assertTrue("源码缺失：${file.path}", file.isFile)
        return file.readText()
    }

    private companion object {
        const val SOURCE_REL = "io/legado/app/ui/config/preview/PreviewSheets.kt"
    }
}
