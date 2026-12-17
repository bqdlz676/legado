package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 三弹窗字体槽位收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 书签 / 换封面 / 正文编辑三弹窗内的平台裸族字面量一律收口到
 * [io.legado.app.ui.book.read.ink.InkFonts] Compose 槽位：
 * ① 源码不再出现 `FontFamily.Serif` / `FontFamily.SansSerif` 内联字面量；
 * ② 源码经 InkFonts 槽位取族（composeTitleFamily / composeFamily / composeSansFamily）。
 *
 * 根目录候选同时兼容模块内单测（src/main/java）与 CI 仓库根 cwd（app/src/main/java）；
 * relPath 相对 sourceRoot 书写，避免前缀翻倍。
 */
class BookmarkCoverContentDialogFamilyGuardTest {

    @Test
    fun `dialog sources carry no inline platform family literal`() {
        val violations = mutableListOf<String>()
        dialogSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif") || source.contains("FontFamily.SansSerif")) {
                violations.add(relative)
            }
        }
        assertTrue("三弹窗不得内联 Serif / SansSerif 族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `dialog sources resolve family through InkFonts slots`() {
        val violations = mutableListOf<String>()
        dialogSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) {
                violations.add("$relative 未经 InkFonts 槽位取族")
            }
        }
        assertTrue("三弹窗族选择必须走 InkFonts 单源：$violations", violations.isEmpty())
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
        val dialogSources = listOf(
            "io/legado/app/ui/components/dialog/BookmarkDialog.kt",
            "io/legado/app/ui/components/dialog/ChangeCoverDialog.kt",
            "io/legado/app/ui/components/dialog/ContentEditDialog.kt",
        )
    }
}
