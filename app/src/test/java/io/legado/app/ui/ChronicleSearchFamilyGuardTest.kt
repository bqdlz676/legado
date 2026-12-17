package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 字体族槽位收口守卫（wip/SCREEN-SERIF-TOKEN-29）。
 *
 * ChronicleScreen 与 SearchResultList 的裸字体族必须收口到 InkFonts 槽位：
 * 正文/说明/标签/按钮文案走 composeFamily，标题走 composeTitleFamily，
 * 无衬线走 composeSansFamily；两主源码全文不得再出现 FontFamily.Serif /
 * FontFamily.SansSerif 的裸写法，且必须引用 InkFonts。
 *
 * 纯 JVM 测试：仅 junit + java.io.File，不触达 Compose / UI 运行时。
 */
class ChronicleSearchFamilyGuardTest {

    @Test
    fun `chronicle and search list use InkFonts slots instead of raw serif`() {
        sourceFiles.forEach { relativePath ->
            val source = File(sourceRoot, relativePath)
            assertTrue("source file missing: $relativePath", source.isFile)
            val text = source.readText()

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

    private val sourceRoot: File by lazy {
        // 候选依次兼容本地仓根与 CI 工作区（/home/runner/work/legado/legado）cwd。
        sequenceOf(
            File("app/src/main/java"),
            File("src/main/java"),
            File("legado/app/src/main/java")
        ).first { it.isDirectory }
    }

    private companion object {
        val sourceFiles = listOf(
            "io/legado/app/ui/map/chronicle/ChronicleScreen.kt",
            "io/legado/app/ui/main/search/SearchResultList.kt"
        )
    }
}
