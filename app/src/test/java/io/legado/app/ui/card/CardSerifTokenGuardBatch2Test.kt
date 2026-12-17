package io.legado.app.ui.card

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 静态守卫：本批收口的两张卡片源码不得再写裸系统族字面量，族一律走 InkFonts 槽位。
 *
 * 为什么只读这两件：本批收口的裸族名就在 EmptyStateCard / SearchResultCard；
 * 其余卡片族槽收口由前批守卫或后续批次覆盖（TopicMarxCard 另单负责），守卫不越界断言。
 * 守卫只读源码文本，不引 android 依赖，纯 JVM 可跑；不使用 assumeTrue，根目录缺失即直接失败。
 */
class CardSerifTokenGuardBatch2Test {

    private val cardSources = listOf(
        "io/legado/app/ui/card/EmptyStateCard.kt",
        "io/legado/app/ui/card/SearchResultCard.kt",
    )

    private val bannedLiterals = listOf("FontFamily.Serif", "FontFamily.SansSerif")

    @Test
    fun `两张卡片源码族名一律走 InkFonts 槽位`() {
        cardSources.forEach { relativePath ->
            val source = File(sourceRoot, relativePath).readText().lines()
                .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
                .joinToString("\n")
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

    private val sourceRoot: File by lazy {
        val workspace = System.getenv("GITHUB_WORKSPACE")
        sequenceOf(
            File("src/main/java"),
            File("app/src/main/java"),
            if (workspace != null) File(workspace, "app/src/main/java") else null,
        ).filterNotNull().first { it.isDirectory }
    }
}
