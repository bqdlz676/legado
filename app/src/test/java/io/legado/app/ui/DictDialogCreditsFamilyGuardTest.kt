package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 取词弹窗 / 出处页字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 两处界面的族选择一律走 [io.legado.app.ui.book.read.ink.InkFonts] 槽位单源，
 * 组件内不再内联平台 Serif / SansSerif 族字面量。本测试以源码文本做负向 + 正向双向守护：
 * ① 两文件不再出现内联 FontFamily.Serif / FontFamily.SansSerif 字面量；
 * ② 两文件都经 InkFonts 槽位取族。
 *
 * 根解析兼容两种工作目录：CI 检出根 /home/runner/work/legado/legado 下取 app/src/main/java，
 * 本地从 app/ 目录运行时回落 src/main/java。
 */
class DictDialogCreditsFamilyGuardTest {

    @Test
    fun `dict and credits sources carry no inline serif or sans family literal`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) {
                violations.add("$relative 仍内联 FontFamily.Serif")
            }
            if (source.contains("FontFamily.SansSerif")) {
                violations.add("$relative 仍内联 FontFamily.SansSerif")
            }
        }
        assertTrue("不得内联平台 Serif / SansSerif 族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `dict and credits sources resolve family through InkFonts slots`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) {
                violations.add("$relative 未引用 InkFonts 槽位")
            }
        }
        assertTrue("族选择必须经 InkFonts 槽位收口：$violations", violations.isEmpty())
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        val guardedSources = listOf(
            "io/legado/app/ui/dict/DictDialog.kt",
            "io/legado/app/ui/credits/DataCreditsActivity.kt",
        )
    }
}
