package io.legado.app.ui.map

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 地图两屏字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 四渡赤水推演壳与相对论演示覆盖层内联的 Serif 族一律走 [io.legado.app.ui.book.read.ink.InkFonts]
 * 单源槽位：标题 [InkFonts.composeTitleFamily]、正文 [InkFonts.composeFamily]、
 * 无衬线 [InkFonts.composeSansFamily]；屏面内不再内联平台族字面量。
 * 本测以源码文本做负向 + 正向双向守护：
 * ① 两文件不再出现内联 FontFamily.Serif / FontFamily.SansSerif 字面量；
 * ② 两文件都引用 InkFonts 槽位。
 */
class MapFamilyGuardTest {

    @Test
    fun `map screen sources carry no inline family literal`() {
        val violations = mutableListOf<String>()
        mapSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 含 FontFamily.Serif")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 含 FontFamily.SansSerif")
        }
        assertTrue("地图屏面不得内联 Serif/SansSerif 族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `map screen sources resolve family through InkFonts`() {
        val violations = mutableListOf<String>()
        mapSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) violations.add("$relative 未引用 InkFonts 槽位")
        }
        assertTrue("地图屏面族选择必须收口到 InkFonts：$violations", violations.isEmpty())
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative（根候选 ${candidateRoots().joinToString("|")}）", file.isFile)
        return file.readText()
    }

    /**
     * 源码根兼容两种工作目录：本地仓根 / Gradle 模块目录 app/，以及 CI
     * （/home/runner/work/legado/legado 仓根或其 app 子目录）；逐级向上回退。
     */
    private val sourceRoot: File by lazy { resolveSourceRoot() }

    private fun resolveSourceRoot(): File {
        candidateRoots().forEach { root ->
            when {
                File(root, "app/src/main/java").isDirectory -> return File(root, "app/src/main/java")
                File(root, "src/main/java").isDirectory -> return File(root, "src/main/java")
            }
        }
        return File(".")
    }

    private fun candidateRoots(): List<File> {
        val here = File(".").canonicalFile
        val walkUp = generateSequence(here) { it.parentFile }.take(4).toList()
        val ciRoots = listOf(
            File("/home/runner/work/legado/legado"),
            File("/home/runner/work/legado/legado/app"),
        )
        return (walkUp + ciRoots).distinct()
    }

    private companion object {
        val mapSources = listOf(
            "io/legado/app/ui/map/crossing/shell/CrossingShell.kt",
            "io/legado/app/ui/map/globe/relativity/RelativityDemoOverlay.kt",
        )
    }
}
