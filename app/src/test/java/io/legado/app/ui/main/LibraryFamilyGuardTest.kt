package io.legado.app.ui.main

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 屏面字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 书架分组管理半屏、馆藏分类浏览页两屏的族选择一律走
 * [io.legado.app.ui.book.read.ink.InkFonts] 槽位（标题 composeTitleFamily /
 * 正文 composeFamily / 无衬线 composeSansFamily），组件内不再内联平台
 * Serif / SansSerif 族字面量。负向 + 正向双向守护：
 * ① 两文件不再出现 FontFamily.Serif / FontFamily.SansSerif 及裸 FontFamily 字面量；
 * ② 两文件都经 InkFonts 槽位取族。
 */
class LibraryFamilyGuardTest {

    @Test
    fun `screen sources carry no inline platform family literal`() {
        val violations = mutableListOf<String>()
        screenSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 含 FontFamily.Serif")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 含 FontFamily.SansSerif")
            if (Regex("FontFamily\\.").containsMatchIn(source)) {
                violations.add("$relative 含裸 FontFamily 字面量")
            }
        }
        assertTrue("屏面组件不得内联平台族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `screen sources resolve family through InkFonts slots`() {
        val violations = mutableListOf<String>()
        screenSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) violations.add("$relative 未引用 InkFonts 槽位")
        }
        assertTrue("屏面组件族选择必须走 InkFonts 单源：$violations", violations.isEmpty())
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy { resolveSourceRoot() }

    private fun resolveSourceRoot(): File {
        // CI cwd 为仓库根（/home/runner/work/legado/legado）；本地 IDE 可能在模块或子目录起测试，
        // 先相对起点，再从 user.dir 向上找含 app/src/main/java 的仓库根。
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .firstOrNull { it.isDirectory }
            ?.let { return it }
        var dir: File? = File(System.getProperty("user.dir", ".") ?: ".").absoluteFile
        while (dir != null) {
            val appMain = File(dir, "app/src/main/java")
            if (appMain.isDirectory) return appMain
            val flatMain = File(dir, "src/main/java")
            if (flatMain.isDirectory) return flatMain
            dir = dir.parentFile
        }
        return File("app/src/main/java")
    }

    private companion object {
        val screenSources = listOf(
            "io/legado/app/ui/main/bookshelf/BookGroupManageSheet.kt",
            "io/legado/app/ui/main/library/LibraryBrowseScreen.kt",
        )
    }
}
