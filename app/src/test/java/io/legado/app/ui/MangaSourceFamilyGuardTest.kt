package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 屏幕裸字体族收口守卫（SCREEN-SERIF-93）。
 *
 * 三目标文件不得再出现裸 FontFamily.Serif / FontFamily.SansSerif，
 * 一律经 InkFonts 门面槽位取用；本测试为纯 JVM 守卫，不依赖 Android / Robolectric / mockk。
 */
class MangaSourceFamilyGuardTest {

    @Test
    fun `manga and source edit files route through InkFonts`() {
        targetFiles.forEach { relPath ->
            val file = File(sourceRoot, relPath)
            assertTrue("目标文件缺失: $relPath", file.isFile)

            val source = source(relPath)
            assertFalse("$relPath 仍含裸 FontFamily.Serif", source.contains("FontFamily.Serif"))
            assertFalse("$relPath 仍含裸 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
            assertTrue("$relPath 未接入 InkFonts 门面槽位", source.contains("InkFonts."))
        }
    }

    /** 读取源码文本；helper 返回 String，禁止对 File 直接调用 contains。 */
    private fun source(relPath: String): String = File(sourceRoot, relPath).readText()

    private val sourceRoot: File by lazy {
        // 候选依次覆盖：本地仓库根、本地 app 模块目录、CI cwd（/home/runner/work/legado/legado）。
        sequenceOf(
            File("app/src/main/java"),
            File("src/main/java"),
            File("/home/runner/work/legado/legado/app/src/main/java"),
        ).first { it.isDirectory }
    }

    private companion object {
        // relPath 相对 sourceRoot 书写，不带 app/src/main/java/ 前缀以免路径翻倍。
        val targetFiles = listOf(
            "io/legado/app/ui/book/manga/MangaMoreMenuSheet.kt",
            "io/legado/app/ui/book/manga/ReadMangaActivity.kt",
            "io/legado/app/ui/book/source/edit/BookSourceEditActivity.kt",
        )
    }
}
