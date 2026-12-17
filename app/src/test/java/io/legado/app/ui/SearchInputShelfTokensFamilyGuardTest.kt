package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 搜索输入栏 / 书架 token 字体族收口守卫（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * SearchInputBar.kt 与 ShelfTokens.kt 的裸平台衬线族（FontFamily.Serif）一律收口到
 * InkFonts 槽位（composeTitleFamily / composeFamily / composeSansFamily）。本测试双向守护：
 * ① 两文件不再出现内联 FontFamily.Serif / FontFamily.SansSerif 字面量；
 * ② 两文件都引用 InkFonts 槽位取族。
 *
 * 根解析候选同时覆盖本地源码树与 CI 检出目录（/home/runner/work/legado/legado 下为
 * app/src/main/java）；helper 仅返回源码字符串，断言作用于字符串而非 File 对象。
 */
class SearchInputShelfTokensFamilyGuardTest {

    @Test
    fun `搜索栏与书架token不再内联平台衬线族并收口InkFonts槽位`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 仍内联 FontFamily.Serif")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 仍内联 FontFamily.SansSerif")
            if (!source.contains("InkFonts.")) violations.add("$relative 未引用 InkFonts 槽位")
        }
        assertTrue("字体族必须收口 InkFonts 槽位：$violations", violations.isEmpty())
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        val guardedSources = listOf(
            "io/legado/app/ui/main/search/SearchInputBar.kt",
            "io/legado/app/ui/main/bookshelf/ShelfTokens.kt",
        )
    }
}
