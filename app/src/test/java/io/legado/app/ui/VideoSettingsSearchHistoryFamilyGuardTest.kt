package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 字体族槽位收口守卫（wip/SCREEN-SERIF-TOKEN-31）。
 *
 * VideoSettingsDialog 与 SearchHistoryPanel 的裸字体族必须收口到 InkFonts 槽位：
 * 正文 / 说明 / 标签 / chip 文案走 composeFamily，标题走 composeTitleFamily，
 * 无衬线走 composeSansFamily；两主源码全文不得再出现 FontFamily.Serif /
 * FontFamily.SansSerif 裸写法，且必须引用 InkFonts。
 *
 * 纯 JVM 测试：仅 junit + java.io.File，不触达 Compose / UI 运行时。
 */
class VideoSettingsSearchHistoryFamilyGuardTest {

    @Test
    fun `video settings dialog and search history panel use InkFonts slots`() {
        sourceFiles.forEach { relativePath ->
            val text = sourceText(relativePath)
            assertFalse(
                "raw FontFamily.Serif remains in $relativePath",
                text.contains("FontFamily.Serif")
            )
            assertFalse(
                "raw FontFamily.SansSerif remains in $relativePath",
                text.contains("FontFamily.SansSerif")
            )
            assertTrue(
                "$relativePath must reference InkFonts slots",
                text.contains("InkFonts.")
            )
        }
    }

    /** 读取源码全文；断言作用在返回的 String 上，不对 File 直接调 contains。 */
    private fun sourceText(relativePath: String): String {
        val source = File(sourceRoot, relativePath)
        assertTrue("source file missing: $relativePath", source.isFile)
        return source.readText()
    }

    private val sourceRoot: File by lazy {
        // 候选依次兼容本地仓根与 CI 工作区（/home/runner/work/legado/legado）cwd。
        sequenceOf(
            File("app/src/main/java"),
            File("src/main/java"),
            File("legado/app/src/main/java"),
            File("/home/runner/work/legado/legado/app/src/main/java")
        ).first { it.isDirectory }
    }

    private companion object {
        val sourceFiles = listOf(
            "io/legado/app/ui/components/dialog/VideoSettingsDialog.kt",
            "io/legado/app/ui/main/search/SearchHistoryPanel.kt"
        )
    }
}
