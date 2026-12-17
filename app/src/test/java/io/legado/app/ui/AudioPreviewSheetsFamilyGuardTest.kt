package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * AudioPreviewSheets 字体槽位收口护栏（纯 JVM 源码静态单测，不起 Android / Compose 宿主）。
 *
 * 朗读队列 / 淡入淡出包络 / 断点续播三个查看面板内的族选择一律走
 * [io.legado.app.ui.book.read.ink.InkFonts] 槽位，组件源码不再内联平台
 * Serif / SansSerif 族字面量。双向守护：
 *  ① 源码不再出现 `FontFamily.Serif` / `FontFamily.SansSerif`；
 *  ② 源码经 InkFonts 槽位取族。
 */
class AudioPreviewSheetsFamilyGuardTest {

    @Test
    fun `audio preview sheets carry no inline serif or sans family literal`() {
        val source = readSource(TARGET_REL)
        assertTrue("源码不得内联 FontFamily.Serif", !source.contains("FontFamily.Serif"))
        assertTrue("源码不得内联 FontFamily.SansSerif", !source.contains("FontFamily.SansSerif"))
    }

    @Test
    fun `audio preview sheets resolve family through InkFonts slots`() {
        val source = readSource(TARGET_REL)
        assertTrue("源码须经 InkFonts 槽位取族", source.contains("InkFonts."))
    }

    // helper 返回源码文本 String；存在性先断言，再 readText，不对 File 直接 contains。
    private fun readSource(relPath: String): String {
        val file = File(sourceRoot, relPath)
        assertTrue("源码缺失：$relPath", file.isFile)
        return file.readText(Charsets.UTF_8)
    }

    // 兼容仓根（CI cwd /home/runner/work/legado/legado）与 app 模块根两种测试工作目录；
    // relPath 相对 sourceRoot 写，不再重复 app/src/main/java 前缀，避免路径翻倍。
    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .firstOrNull { it.isDirectory }
            ?: error("找不到主源码根：app/src/main/java")
    }

    private companion object {
        const val TARGET_REL = "io/legado/app/ui/config/preview/AudioPreviewSheets.kt"
    }
}
