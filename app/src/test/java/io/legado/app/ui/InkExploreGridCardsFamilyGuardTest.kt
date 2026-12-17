package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 发现页两文件字体族守卫（纯 JVM，不起 Application / Compose 宿主）。
 *
 * 契约：InkExploreGrid / InkExploreCards 内不再出现裸 `FontFamily.Serif` /
 * `FontFamily.SansSerif`，字体族一律收口到 InkFonts 槽位（composeTitleFamily /
 * composeFamily / composeSansFamily）。路径同时兼容 app 模块根与仓根两种测试工作目录，
 * 兼容 CI 工作目录 /home/runner/work/legado/legado（仓根下以 app/src/main/java 为根）。
 */
class InkExploreGridCardsFamilyGuardTest {

    @Test
    fun `explore grid and cards source files exist and route to InkFonts slots`() {
        val missing = familySources.filterNot { File(sourceRoot(), it).isFile }
        assertTrue("发现页源码缺失: $missing", missing.isEmpty())

        familySources.forEach { relPath ->
            val source = source(relPath)
            assertTrue("$relPath 不得残留裸 FontFamily.Serif", !source.contains("FontFamily.Serif"))
            assertTrue("$relPath 不得残留裸 FontFamily.SansSerif", !source.contains("FontFamily.SansSerif"))
            assertTrue("$relPath 字体族须收口到 InkFonts 槽位", source.contains("InkFonts."))
        }
    }

    /** 源码根：仓根候选 app/src/main/java 在前，模块根候选 src/main/java 兜底。 */
    private fun sourceRoot(): File =
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .firstOrNull { it.isDirectory }
            ?: error("Missing source root: app/src/main/java or src/main/java")

    /** 读取源码文本；relPath 相对 [sourceRoot]，避免路径前缀翻倍。 */
    private fun source(relPath: String): String {
        val file = File(sourceRoot(), relPath)
        assertTrue("Source missing: $relPath", file.isFile)
        return file.readText(Charsets.UTF_8)
    }

    private companion object {
        val familySources = listOf(
            "io/legado/app/ui/main/explore/InkExploreGrid.kt",
            "io/legado/app/ui/main/explore/InkExploreCards.kt",
        )
    }
}
