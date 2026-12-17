package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 地球仪宿主 / 书源校验弹窗字体槽位收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 三处源码——相对论舞台挂载层、地球仪壳宿主、书源校验配置弹窗——的族选择一律走
 * [io.legado.app.ui.book.read.ink.InkFonts] 单源槽位，文件内不再内联平台
 * Serif / SansSerif 族字面量。本测试以源码文本做负向 + 正向双向守护：
 * ① 三文件不再出现 `FontFamily.Serif` / `FontFamily.SansSerif` 裸族字面量；
 * ② 三文件均引用 InkFonts 槽位取族。
 *
 * 根候选兼容本地模块根与 CI 工作目录（/home/runner/work/legado/legado）；
 * relPath 相对 sourceRoot 书写，避免前缀翻倍。
 */
class GlobeHostCheckSourceFamilyGuardTest {

    @Test
    fun `target sources carry no bare serif or sans-serif family literal`() {
        val violations = mutableListOf<String>()
        targetSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 残留裸 FontFamily.Serif")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 残留裸 FontFamily.SansSerif")
        }
        assertTrue("目标文件不得内联 Serif / SansSerif 裸族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `target sources resolve family through InkFonts slots`() {
        val violations = mutableListOf<String>()
        targetSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) violations.add("$relative 未引用 InkFonts 字体槽位")
        }
        assertTrue("目标文件族选择必须走 InkFonts 单源槽位：$violations", violations.isEmpty())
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
        val targetSources = listOf(
            "io/legado/app/ui/map/globe/host/RelativityStageMount.kt",
            "io/legado/app/ui/map/globe/host/GlobeScreenHost.kt",
            "io/legado/app/ui/config/CheckSourceConfig.kt",
        )
    }
}
