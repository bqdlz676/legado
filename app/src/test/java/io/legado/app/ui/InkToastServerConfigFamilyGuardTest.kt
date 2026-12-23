package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * InkToast / ServerConfigDialog 字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 两个组件内联的平台族字面量一律收口到 [io.legado.app.ui.book.read.ink.InkFonts] 槽位：
 * ① 两文件不得再出现内联 FontFamily.Serif / FontFamily.SansSerif 字面量；
 * ② 两文件必须引用 InkFonts，经其 Compose 槽位取族。
 *
 * 根解析同时兼容模块根 cwd（src/main/java）与仓库根 cwd（app/src/main/java，CI 口径）。
 */
class InkToastServerConfigFamilyGuardTest {

    @Test
    fun `guarded sources carry no inline serif or sans family literal`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 残留 FontFamily.Serif")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 残留 FontFamily.SansSerif")
        }
        assertTrue("组件族选择必须收口到 InkFonts 槽位：$violations", violations.isEmpty())
    }

    @Test
    fun `guarded sources resolve family through InkFonts slot`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) violations.add("$relative 未引用 InkFonts 槽位")
        }
        assertTrue("组件必须经 InkFonts 槽位取族：$violations", violations.isEmpty())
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
            "io/legado/app/ui/components/InkToast.kt",
            "io/legado/app/ui/components/dialog/ServerConfigDialog.kt",
        )
    }
}
