package io.legado.app.ui.main

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 发现页 / 名物图鉴页字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 两屏内联的平台 Serif / SansSerif 族字面量一律收口到
 * [io.legado.app.ui.book.read.ink.InkFonts] 槽位（标题 composeTitleFamily、
 * 正文 composeFamily、无衬线 composeSansFamily），组件内不再直接写裸族字面量。
 * 本测试以源码文本做负向 + 正向双向守护：
 * ① 两文件不再出现内联 Serif / SansSerif 族字面量；
 * ② 两文件都经 InkFonts 槽位取族。
 */
class ExploreFamilyGuardTest {

    @Test
    fun `两屏源码不含内联 Serif 与 SansSerif 族字面量`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 含 FontFamily.Serif")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 含 FontFamily.SansSerif")
        }
        assertTrue("两屏不得内联平台族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `两屏源码经 InkFonts 槽位取族`() {
        val violations = mutableListOf<String>()
        familySources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) violations.add("$relative 未引用 InkFonts 槽位")
        }
        assertTrue("两屏族选择必须走 InkFonts 单源：$violations", violations.isEmpty())
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy {
        // 多候选起点兼容 CI cwd：仓库根跑测试时取 app/src/main/java，app 模块目录下跑时取 src/main/java。
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        // 负向守护：拆分后发现页入口 / 列 / 骨架三段同包文件全覆盖，任一段都不许回流内联族字面量。
        val guardedSources = listOf(
            "io/legado/app/ui/main/library/ArtifactAtlasScreen.kt",
            "io/legado/app/ui/main/explore/InkExploreScreen.kt",
            "io/legado/app/ui/main/explore/ExploreColumns.kt",
            "io/legado/app/ui/main/explore/ExploreSkeleton.kt",
        )

        // 正向守护：实际渲染文字、需要走 InkFonts 槽位的文件；入口壳 / 骨架块不取族，不在此列。
        val familySources = listOf(
            "io/legado/app/ui/main/library/ArtifactAtlasScreen.kt",
            "io/legado/app/ui/main/explore/ExploreColumns.kt",
        )
    }
}
