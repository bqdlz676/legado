package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 漫画「更多」半屏菜单族收口护栏（纯 JVM 源码静态单测，JUnit4，离线）。
 *
 * 为什么要有这组测试：MangaMoreMenuSheet 的菜单行标签族必须走
 * [io.legado.app.ui.book.read.ink.InkFonts] 单源槽位，组件内不得再内联平台
 * Serif / SansSerif 族字面量。本测试以源码文本做负向 + 正向双向守护：
 * ① 目标文件不再出现内联 Serif / SansSerif 族字面量；
 * ② 目标文件引用 InkFonts，经其 Compose 槽位取族。
 *
 * 注意：本测试只读源码文本，不加载 Compose / Android 运行时，无 Robolectric / mockk / Assume。
 * 本机未执行单测（禁本地编译），通过与否以云端 CI 为准。
 */
class MangaMoreMenuFamilyGuardTest {

    // sourceRoot 声明在引用它的 readSource 之前：先定根目录，再由读取 helper 拼接相对路径。
    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    @Test
    fun `manga more menu sheet carries no inline serif or sans family literal`() {
        val source = readSource(targetSource)
        assertTrue(
            "菜单行不得内联 Serif 族字面量",
            !source.contains("FontFamily.Serif"),
        )
        assertTrue(
            "菜单行不得内联 SansSerif 族字面量",
            !source.contains("FontFamily.SansSerif"),
        )
    }

    @Test
    fun `manga more menu sheet resolves family through InkFonts`() {
        val source = readSource(targetSource)
        assertTrue("菜单行必须引用 InkFonts 单源族", source.contains("InkFonts"))
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private companion object {
        // 相对 sourceRoot 的路径，不带前缀目录。
        const val targetSource = "io/legado/app/ui/book/manga/MangaMoreMenuSheet.kt"
    }
}
