package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 字体族槽位守卫：NotebookReviewActivity / SpecBookScreen 两屏不得再出现裸
 * [androidx.compose.ui.text.font.FontFamily.Serif] / [androidx.compose.ui.text.font.FontFamily.SansSerif]，
 * 一律收口到 [io.legado.app.ui.book.read.ink.InkFonts] 的 Compose 槽位。
 *
 * 纯 JVM 单测：仅 junit 断言 + [java.io.File] 读源码，不依赖 android 框架、不用 Assume/assumeTrue。
 * 根解析候选兼容本地 cwd 与 CI cwd（/home/runner/work/legado/legado）。
 */
class NotebookSpecFamilyGuardTest {

    private val targets = listOf(
        "io/legado/app/ui/notebook/NotebookReviewActivity.kt",
        "io/legado/app/ui/skin/spec/SpecBookScreen.kt",
    )

    private val sourceRoot: File by lazy {
        sequenceOf(
            File("app/src/main/java"),
            File("src/main/java"),
            File("legado/app/src/main/java"),
        ).first { it.isDirectory }
    }

    @Test
    fun `bare serif and sans families are routed to InkFonts slots`() {
        val root = sourceRoot
        targets.forEach { relativePath ->
            val file = File(root, relativePath)
            assertTrue("missing source file: $relativePath", file.isFile)
            val text = file.readText()
            assertTrue("$relativePath 仍含裸 FontFamily.Serif", !text.contains("FontFamily.Serif"))
            assertTrue(
                "$relativePath 仍含裸 FontFamily.SansSerif",
                !text.contains("FontFamily.SansSerif")
            )
            assertTrue("$relativePath 未引用 InkFonts 槽位", text.contains("InkFonts."))
        }
    }
}
