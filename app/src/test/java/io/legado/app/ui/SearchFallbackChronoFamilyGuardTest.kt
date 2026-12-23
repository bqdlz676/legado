package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 静态守卫：搜索兜底态 / 纪年时间轴两屏源码不得再写裸系统族字面量，族一律走 InkFonts 槽位。
 *
 * 为什么只读这两件：本单收口的裸族名就在 SearchFallback / ChronoScreen；
 * 其余屏族槽收口由既有守卫或后续批次覆盖，守卫不越界断言。
 * 只读源码文本，不引 android 依赖，纯 JVM 可跑；不使用 JUnit 条件跳过机制，根目录缺失即直接失败。
 */
class SearchFallbackChronoFamilyGuardTest {

    private val guardedSources = listOf(
        "io/legado/app/ui/main/search/SearchFallback.kt",
        "io/legado/app/ui/main/chrono/ChronoScreen.kt",
    )

    private val bannedLiterals = listOf("FontFamily.Serif", "FontFamily.SansSerif")

    @Test
    fun `两屏源码族名一律走 InkFonts 槽位`() {
        guardedSources.forEach { relativePath ->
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

    /**
     * 定位源码文件并读成字符串后返回；helper 不把 java.io.File 抛给断言侧调 contains。
     * 剥掉注释行（块注释续行 `*`、行注释 `//`），避免注释里提到旧族名造成误判。
     */
    private fun sourceText(relativePath: String): String {
        val file = File(sourceRoot, relativePath)
        assertTrue("$relativePath 源码文件不存在", file.isFile)
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
    }

    private val sourceRoot: File by lazy {
        val workspace = System.getenv("GITHUB_WORKSPACE")
        sequenceOf(
            File("app/src/main/java"),
            File("src/main/java"),
            if (workspace != null) File(workspace, "app/src/main/java") else null,
        ).filterNotNull().first { it.isDirectory }
    }
}
