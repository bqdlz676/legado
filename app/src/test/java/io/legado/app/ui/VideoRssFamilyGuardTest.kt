package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 视频页壳 / RSS 收藏夹字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 两屏内联的平台 Serif / SansSerif 族字面量一律收口到
 * [io.legado.app.ui.book.read.ink.InkFonts] 槽位（标题 / 正文 / 无衬线），
 * 组件内不再直接引用裸平台族。本测试以源码文本做负向 + 正向双向守护：
 * ① 两文件不再出现 FontFamily.Serif / FontFamily.SansSerif 字面量；
 * ② 两文件都引用 InkFonts 槽位取族。
 * FontFamily.Monospace 等其他族不在本单范围，原样保留，护栏不做约束。
 */
class VideoRssFamilyGuardTest {

    @Test
    fun `video and rss sources carry no inline serif or sans serif literal`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 残留 FontFamily.Serif")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 残留 FontFamily.SansSerif")
        }
        assertTrue("两屏不得内联平台 Serif / SansSerif 族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `video and rss sources resolve family through InkFonts slots`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("io.legado.app.ui.book.read.ink.InkFonts")) {
                violations.add("$relative 未 import InkFonts")
            }
            if (!source.contains("InkFonts.")) violations.add("$relative 未经 InkFonts 槽位取族")
        }
        assertTrue("两屏族选择必须走 InkFonts 槽位：$violations", violations.isEmpty())
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    // CI 工作目录为仓库根（/home/runner/work/legado/legado），候选 app/src/main/java；
    // 本地模块目录运行时回落 src/main/java，两候选均在序列内。
    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        val guardedSources = listOf(
            "io/legado/app/ui/video/VideoPageShell.kt",
            "io/legado/app/ui/rss/favorites/RssFavoritesScreen.kt",
        )
    }
}
