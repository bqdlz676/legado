package io.legado.app.ui.book

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 静态守卫：MangaMenu 与 BgTextConfigPanel 收口后的源码不得再写裸系统族字面量，
 * 族一律走 InkFonts 槽位（composeFamily / composeSansFamily / composeTitleFamily）。
 *
 * 只读源码文本，不引 android 依赖，纯 JVM 可跑；不使用 Assume，根目录缺失即直接失败。
 * 为什么只守这两件：本批收口的裸族名就在 MangaMenu / BgTextConfigPanel，其余阅读层
 * 面板由后续批次覆盖，守卫不越界断言。
 */
class ReadMangaBgFamilyGuardTest {

    private val sourceFiles = listOf(
        "io/legado/app/ui/book/read/MangaMenu.kt",
        "io/legado/app/ui/book/read/config/BgTextConfigPanel.kt",
    )

    private val bannedLiterals = listOf("FontFamily.Serif", "FontFamily.SansSerif")

    @Test
    fun `菜单与背景面板源码族名一律走 InkFonts 槽位`() {
        sourceFiles.forEach { relativePath ->
            val source = sourceText(relativePath)
            bannedLiterals.forEach { literal ->
                assertFalse(
                    "$relativePath 不得再写裸 $literal，族须取 InkFonts 槽位",
                    source.contains(literal),
                )
            }
            assertTrue(
                "$relativePath 族取值应引用 InkFonts 槽位",
                source.contains("InkFonts."),
            )
        }
    }

    /** 守卫 helper：返回源码字符串，不允许对 File 直接做 contains 判定。 */
    private fun sourceText(relativePath: String): String {
        val file = File(sourceRoot, relativePath)
        assertTrue("缺失源码文件: $relativePath", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy {
        val workspace = System.getenv("GITHUB_WORKSPACE")
        sequenceOf(
            File("app/src/main/java"),
            File("src/main/java"),
            File("/home/runner/work/legado/legado/app/src/main/java"),
            if (workspace != null) File(workspace, "app/src/main/java") else null,
        ).filterNotNull().first { it.isDirectory }
    }
}
