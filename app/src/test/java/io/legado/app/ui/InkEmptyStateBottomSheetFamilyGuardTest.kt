package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * InkEmptyState / InkBottomSheet 字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 两组件内不再内联裸 `FontFamily.Serif` / `FontFamily.SansSerif` 字面量，族选择一律走
 * [io.legado.app.ui.book.read.ink.InkFonts] 槽位（标题走 composeTitleFamily，说明 / 正文走
 * composeFamily，原 SansSerif 走 composeSansFamily）。本测试以源码文本做负向 + 正向双向守护：
 * ① 两文件不再出现内联 Serif / SansSerif 族字面量；
 * ② 两文件都引用 InkFonts 槽位。
 *
 * 说明：sourceRoot 候选依次为 `src/main/java`、`app/src/main/java`，同时兼容本地仓库根与
 * CI cwd `/home/runner/work/legado/legado`；relPath 相对 sourceRoot 书写，避免路径前缀翻倍。
 */
class InkEmptyStateBottomSheetFamilyGuardTest {

    @Test
    fun `emptyStateAndBottomSheetCarryNoInlineSerifOrSansLiteral`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 残留内联 Serif 族字面量")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 残留内联 SansSerif 族字面量")
        }
        assertTrue("空态 / 底部抽屉组件不得内联平台族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `emptyStateAndBottomSheetResolveFamilyThroughInkFonts`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) violations.add("$relative 未引用 InkFonts 槽位")
        }
        assertTrue("空态 / 底部抽屉族选择必须走 InkFonts 单源：$violations", violations.isEmpty())
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        val guardedSources = listOf(
            "io/legado/app/ui/components/InkEmptyState.kt",
            "io/legado/app/ui/components/InkBottomSheet.kt",
        )
    }
}
