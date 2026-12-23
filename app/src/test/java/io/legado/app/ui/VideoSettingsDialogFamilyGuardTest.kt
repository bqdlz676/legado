package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 视频设置弹窗 · 字体族槽位收口护栏（纯 JVM 源码静态单测，不起 Application / Compose 宿主）。
 *
 * 守护口径（SCREEN-SERIF-74）：
 *  ① 主文件不再内联平台 Serif / SansSerif 族字面量；
 *  ② 族选择一律经 [io.legado.app.ui.book.read.ink.InkFonts] 槽位取用。
 *
 * 仅依赖 junit 与 java.io.File；不引 android.*、不用 Assume。
 */
class VideoSettingsDialogFamilyGuardTest {

    @Test
    fun `主文件不再内联 Serif SansSerif 族字面量`() {
        val source = readSource(RELATIVE_PATH)
        assertTrue("主文件不得内联 FontFamily.Serif", !source.contains("FontFamily.Serif"))
        assertTrue("主文件不得内联 FontFamily.SansSerif", !source.contains("FontFamily.SansSerif"))
    }

    @Test
    fun `族选择经 InkFonts 槽位取用`() {
        val source = readSource(RELATIVE_PATH)
        assertTrue("主文件须引用 InkFonts 槽位", source.contains("InkFonts."))
    }

    private fun readSource(rel: String): String {
        val file = File(sourceRoot, rel)
        assertTrue("源码缺失：$rel（cwd=${File(".").absolutePath}）", file.isFile)
        return file.readText(Charsets.UTF_8)
    }

    private val sourceRoot: File by lazy {
        // 兼容两种测试工作目录：CI 仓根（/home/runner/work/legado/legado）下取 app/src/main/java；
        // IDE 从 app 模块根运行时取 src/main/java。rel 相对 sourceRoot 拼接，避免前缀翻倍。
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        const val RELATIVE_PATH =
            "io/legado/app/ui/components/dialog/VideoSettingsDialog.kt"
    }
}
