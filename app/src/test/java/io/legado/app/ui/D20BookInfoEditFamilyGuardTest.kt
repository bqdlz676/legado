package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 字体族槽位收口守卫（纯 JVM，不触达 Android / Compose / Assume）。
 *
 * 把守 SCREEN-SERIF-67：D20PanelCommon 与 BookInfoEditScreen 不得残留裸
 * `FontFamily.Serif` / `FontFamily.SansSerif`，全部经 [io.legado.app.ui.book.read.ink.InkFonts]
 * 槽位取用；`FontFamily.Monospace` 等其他族不在本单管辖范围，原样保留。
 *
 * 断言只作用于源码字符串（helper 返回 `file.readText()`），不对 java.io.File 直接调 `contains`。
 */
class D20BookInfoEditFamilyGuardTest {

    /** 本单唯一允许改动的两个主源码文件（相对仓库根）。 */
    private val mainFiles = listOf(
        "app/src/main/java/io/legado/app/ui/book/read/ink/D20PanelCommon.kt",
        "app/src/main/java/io/legado/app/ui/book/info/edit/BookInfoEditScreen.kt",
    )

    @Test
    fun `两文件不残留裸 Serif 或 SansSerif 且经 InkFonts 槽位取用`() {
        val root = repositoryRoot()
        mainFiles.forEach { rel ->
            val file = File(root, rel)
            assertTrue("文件必须存在: ${file.absolutePath}", file.isFile)
            val source = sourceText(file)
            assertFalse("不得残留 FontFamily.Serif: $rel", source.contains("FontFamily.Serif"))
            assertFalse("不得残留 FontFamily.SansSerif: $rel", source.contains("FontFamily.SansSerif"))
            assertTrue("必须经 InkFonts 槽位取用字体族: $rel", source.contains("InkFonts."))
        }
    }

    /** 读取源码文本；断言只作用于返回的 String，不对 java.io.File 直接调 contains。 */
    private fun sourceText(file: File): String = file.readText()

    /**
     * 从 user.dir 向上找含 `app/src/main` 的仓库根；兼容本地 cwd 与 CI
     * `/home/runner/work/legado/legado` 两种工作目录。
     */
    private fun repositoryRoot(): File {
        val cwd = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        return generateSequence(cwd) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }
}
