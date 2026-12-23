package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 字体族槽位收口护栏（纯 JVM 静态单测，不依赖 Android / Compose 运行时，无 Assume）。
 *
 * ToolScaffold 与 AutoTaskScreen 的裸 FontFamily.Serif / SansSerif 必须收口到
 * [io.legado.app.ui.book.read.ink.InkFonts] 三槽位（标题 / 正文 / 无衬线）。
 * 本测试机械断言两主源码：① 不再出现裸 Serif / SansSerif 与其 import；② 已接入 InkFonts。
 * FontFamily.Monospace 等其他族不在本单禁止范围，原样保留。
 */
class ToolScaffoldAutoTaskFamilyGuardTest {

    private val guardedFiles = listOf(
        "io/legado/app/ui/components/ToolScaffold.kt",
        "io/legado/app/ui/autoTask/AutoTaskScreen.kt",
    )

    @Test
    fun `guarded screens use InkFonts slots instead of bare system families`() {
        guardedFiles.forEach { relative ->
            val source = File(sourceRoot, relative).readText()
            assertTrue("$relative 缺少 InkFonts 导入", source.contains("io.legado.app.ui.book.read.ink.InkFonts"))
            assertTrue("$relative 未引用 InkFonts 槽位", source.contains("InkFonts."))
            assertTrue("$relative 残留裸 FontFamily.Serif", !source.contains("FontFamily.Serif"))
            assertTrue("$relative 残留裸 FontFamily.SansSerif", !source.contains("FontFamily.SansSerif"))
            assertTrue("$relative 残留裸 FontFamily import", !source.contains("import androidx.compose.ui.text.font.FontFamily"))
        }
    }

    // 根解析候选：兼容本机 cwd、app/ 子目录与 CI cwd /home/runner/work/legado/legado。
    private val sourceRoot: File by lazy {
        sequenceOf(
            File("app/src/main/java"),
            File("src/main/java"),
            File("/home/runner/work/legado/legado/app/src/main/java"),
        ).first { it.isDirectory }
    }
}
