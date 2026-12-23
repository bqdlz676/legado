package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SelectionActionBar 字体族槽位收口守卫（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 规则（SCREEN-SERIF-75）：
 *  1. 组件内不再内联裸平台族字面量 `FontFamily.Serif` / `FontFamily.SansSerif`；
 *  2. 族选择一律经 [io.legado.app.ui.book.read.ink.InkFonts] 槽位取用；
 *  3. 标题 / 数值大字走 composeTitleFamily，其余正文 / 标签 / 芯片走 composeFamily / composeSansFamily，
 *     原 Serif 不得改入 sans 槽。
 *
 * 源码读取兼容两种测试工作目录：仓根（CI cwd `/home/runner/work/legado/legado`，候选 `app/src/main/java`）
 * 与 app 模块根（候选 `src/main/java`）；relPath 相对 sourceRoot 书写，避免前缀翻倍。
 */
class SelectionActionBarFamilyGuardTest {

    @Test
    fun `selection action bar carries no inline serif or sans family literal`() {
        val source = readSource(REL_PATH)
        assertTrue("SelectionActionBar.kt 不得内联 FontFamily.Serif", !source.contains("FontFamily.Serif"))
        assertTrue("SelectionActionBar.kt 不得内联 FontFamily.SansSerif", !source.contains("FontFamily.SansSerif"))
    }

    @Test
    fun `selection action bar resolves family through InkFonts slots`() {
        val source = readSource(REL_PATH)
        assertTrue("SelectionActionBar.kt 须引用 InkFonts 字体槽位", source.contains("InkFonts."))
    }

    private fun readSource(relPath: String): String {
        val file = File(sourceRoot, relPath)
        assertTrue("源码缺失：$relPath", file.isFile)
        return file.readText(Charsets.UTF_8)
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        const val REL_PATH = "io/legado/app/ui/components/SelectionActionBar.kt"
    }
}
