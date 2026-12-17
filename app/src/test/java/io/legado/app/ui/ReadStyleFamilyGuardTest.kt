package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 阅读样式面板字体族收口护栏（纯 JVM 源码静态单测，仅 JUnit + java.io.File，
 * 不依赖 Android / Compose / Robolectric / mockk / Assume）。
 *
 * 守护口径：ReadStylePanel.kt 内不再内联平台 Serif / SansSerif 族字面量，
 * 族选择一律经 InkFonts 单源槽位取出；本测试对源码文本做负向 + 正向双向断言。
 * 仅读源码文本，不启动任何 Compose / Android 运行时；本机未执行单测（禁本地编译），
 * 通过与否以云端 CI 为准。
 */
class ReadStyleFamilyGuardTest {

    /** 源码根候选：兼容仓库根 cwd（app/src/main/java）与模块 cwd（src/main/java）。 */
    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    private val targetSource: String
        get() = readSource(targetRelativePath)

    @Test
    fun `panel carries no inline serif or sans-serif family literal`() {
        val source = targetSource
        assertTrue(
            "ReadStylePanel.kt 不得内联 Serif / SansSerif 族字面量",
            !source.contains("Serif") && !source.contains("SansSerif")
        )
    }

    @Test
    fun `panel resolves family through InkFonts slot`() {
        val source = targetSource
        assertTrue(
            "ReadStylePanel.kt 必须经 InkFonts. 槽位取族",
            source.contains("InkFonts.")
        )
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private companion object {
        const val targetRelativePath =
            "io/legado/app/ui/book/read/config/ReadStylePanel.kt"
    }
}
