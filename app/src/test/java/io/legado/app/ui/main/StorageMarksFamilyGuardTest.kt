package io.legado.app.ui.main

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 存储 / 书摘两屏面字体族收口守卫（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 两屏面——存储管理页 StorageScreen、书摘页 MarksScreen——的族选择一律走
 * [io.legado.app.ui.book.read.ink.InkFonts] 三槽位：标题 composeTitleFamily、正文 composeFamily、
 * 无衬线 composeSansFamily；组件内不再内联平台 Serif / SansSerif 族字面量。
 * 本测试以源码文本做负向 + 正向双向守护：
 * ① 两文件不再出现 FontFamily.Serif / FontFamily.SansSerif 字面量；
 * ② 两文件都经 InkFonts. 槽位取族。
 *
 * 根解析多候选：兼容仓根（app/src/main/java）与 app 模块作 cwd（src/main/java）两种起点。
 */
class StorageMarksFamilyGuardTest {

    @Test
    fun `两屏面源码不再内联平台 Serif 与 SansSerif 族字面量`() {
        val violations = mutableListOf<String>()
        screenSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 残留 Serif 字面量")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 残留 SansSerif 字面量")
        }
        assertTrue("两屏面不得内联平台字体族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `两屏面源码经 InkFonts 槽位取族`() {
        val violations = mutableListOf<String>()
        screenSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) violations.add("$relative 未引用 InkFonts 槽位")
        }
        assertTrue("两屏面族选择必须走 InkFonts 单源：$violations", violations.isEmpty())
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        val screenSources = listOf(
            "io/legado/app/ui/main/storage/StorageScreen.kt",
            "io/legado/app/ui/main/marks/MarksScreen.kt",
        )
    }
}
