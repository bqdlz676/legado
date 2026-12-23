package io.legado.app.ui.book

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 书源管理 Sheet / 音频播放屏字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 两屏内联的平台 Serif / SansSerif 族字面量一律收口到
 * [io.legado.app.ui.book.read.ink.InkFonts] 槽位：标题走 composeTitleFamily、
 * 正文走 composeFamily、无衬线小字走 composeSansFamily。本测试以源码文本做双向守护：
 * ① 两文件不再出现内联 FontFamily.Serif / FontFamily.SansSerif 字面量；
 * ② 两文件都经 InkFonts 槽位取族。
 *
 * 根目录兼容两种启动位置：CI cwd 为仓库根（app/src/main/java），本地若从 app/ 目录
 * 启动则回落 src/main/java；再向上逐级回退找含 app/src/main/java 的仓库根。
 */
class BookSheetsFamilyGuardTest {

    @Test
    fun `source manage sheet and audio play screen carry no inline serif or sans family literal`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 残留 FontFamily.Serif")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 残留 FontFamily.SansSerif")
        }
        assertTrue("两屏不得内联平台字体族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `source manage sheet and audio play screen resolve family through InkFonts slots`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) violations.add("$relative 未经 InkFonts 槽位取族")
            if (!source.contains("import io.legado.app.ui.book.read.ink.InkFonts")) {
                violations.add("$relative 未导入 InkFonts")
            }
        }
        assertTrue("两屏族选择必须走 InkFonts 单源：$violations", violations.isEmpty())
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .firstOrNull { it.isDirectory }
            ?: walkUpToRepoRoot()
    }

    private fun walkUpToRepoRoot(): File {
        var dir = File(".").canonicalFile
        repeat(6) {
            val probe = File(dir, "app/src/main/java")
            if (probe.isDirectory) return probe
            dir = dir.parentFile ?: return File("app/src/main/java")
        }
        return File("app/src/main/java")
    }

    private companion object {
        val guardedSources = listOf(
            "io/legado/app/ui/book/source/manage/SourceManageSheets.kt",
            "io/legado/app/ui/book/audio/AudioPlayScreen.kt",
        )
    }
}
