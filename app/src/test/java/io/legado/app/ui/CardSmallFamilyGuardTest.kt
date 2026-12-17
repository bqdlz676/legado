package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-85 卡片小族位收口守卫（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 本批收口三件卡片：书架书脊卡 [io.legado.app.ui.card.BookCard]、发现页典籍竖卡
 * [io.legado.app.ui.card.ClassicCard]、设置行卡 [io.legado.app.ui.card.SettingRowCard]。
 * 守卫双向断言：① 三件源码不再出现内联平台裸族字面量 `FontFamily.Serif` /
 * `FontFamily.SansSerif`；② 三件源码均经 [io.legado.app.ui.book.read.ink.InkFonts]
 * 槽位取族。等宽等其他族不在本批范围，本守卫不越界断言。
 *
 * 为什么纯文本读取：卡片族位是编译期解析，单测不启动 Compose；只读源码文本即可守住
 * 「裸族不再回流」。不引 android.*、不使用 Assume；根目录缺失即直接失败，不做静默跳过。
 */
class CardSmallFamilyGuardTest {

    @Test
    fun `卡片源码族位一律走 InkFonts 槽位且无裸系统族字面量`() {
        cardSources.forEach { relative ->
            val source = readSource(relative)

            bannedLiterals.forEach { literal ->
                assertFalse(
                    "$relative 不得再写裸 $literal，族须取 InkFonts 槽位",
                    source.contains(literal),
                )
            }
            assertTrue(
                "$relative 族取值应引用 InkFonts 槽位",
                source.contains("InkFonts."),
            )
        }
    }

    /** 读源码文本；文件缺失先断言存在，再回读字符串，不在 File 上直接做 contains。 */
    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    /**
     * 源码根候选：本地与 CI 工作目录下 `app/src/main/java` 均在 cwd 之下；
     * 兼容 CI cwd `/home/runner/work/legado/legado` 与 GITHUB_WORKSPACE 注入两种形态。
     * relPath 相对该根书写，避免前缀翻倍（SCREEN-57 曾因此 FAIL）。
     */
    private val sourceRoot: File by lazy {
        val workspace = System.getenv("GITHUB_WORKSPACE")
        sequenceOf(
            File("src/main/java"),
            File("app/src/main/java"),
            if (workspace != null) File(workspace, "app/src/main/java") else null,
        ).filterNotNull().first { it.isDirectory }
    }

    private companion object {
        val cardSources = listOf(
            "io/legado/app/ui/card/BookCard.kt",
            "io/legado/app/ui/card/ClassicCard.kt",
            "io/legado/app/ui/card/SettingRowCard.kt",
        )

        val bannedLiterals = listOf("FontFamily.Serif", "FontFamily.SansSerif")
    }
}
