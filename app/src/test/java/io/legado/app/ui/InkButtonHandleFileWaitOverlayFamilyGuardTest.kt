package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 三组件字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * SCREEN-SERIF-92：InkButton / HandleFileSheet / WaitOverlay 三处内联的
 * 平台 Serif 族字面量一律收口到 [io.legado.app.ui.book.read.ink.InkFonts] 槽位，
 * 组件内不再出现裸 `FontFamily.Serif` / `FontFamily.SansSerif`。双向守护：
 * ① 负向——源码不含裸平台族字面量；② 正向——源码引用 InkFonts 槽位取值。
 *
 * 根目录候选依次尝试模块内 `src/main/java` 与仓库根 `app/src/main/java`，
 * 兼容本地模块目录与 CI 工作目录（`/home/runner/work/legado/legado`）；
 * relPath 相对 sourceRoot 书写，避免前缀翻倍。
 */
class InkButtonHandleFileWaitOverlayFamilyGuardTest {

    @Test
    fun `target sources carry no bare serif or sans-serif family literal`() {
        val violations = mutableListOf<String>()
        sources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 残留 FontFamily.Serif")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 残留 FontFamily.SansSerif")
        }
        assertTrue("三组件不得内联裸 Serif / SansSerif 族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `target sources resolve family through InkFonts slots`() {
        val violations = mutableListOf<String>()
        sources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) violations.add("$relative 未引用 InkFonts 槽位")
        }
        assertTrue("三组件族选择必须走 InkFonts 槽位：$violations", violations.isEmpty())
    }

    /** 返回源码文本；File 仅用于存在性判定，禁止对 File 直接调 contains。 */
    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        val sources = listOf(
            "io/legado/app/ui/components/InkButton.kt",
            "io/legado/app/ui/components/HandleFileSheet.kt",
            "io/legado/app/ui/components/dialog/WaitOverlay.kt",
        )
    }
}
