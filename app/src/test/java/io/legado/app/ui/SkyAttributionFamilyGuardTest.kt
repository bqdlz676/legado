package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SkyAttribution 裸字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 目标组件内不得再内联平台 Serif / SansSerif 族字面量；族选择一律经
 * [io.legado.app.ui.book.read.ink.InkFonts] 单源取用。本测试对源码文本做
 * 负向 + 正向双向守护：
 * ① 源码存在；
 * ② 源码不含 Serif / SansSerif 裸族字面量；
 * ③ 源码引用 InkFonts 取族。
 */
class SkyAttributionFamilyGuardTest {

    // 注：sourceRoot 声明写在引用它的 readSource 之前，避免成员属性前向引用歧义。
    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    @Test
    fun `sky attribution source carries no bare serif or sans-serif family`() {
        val source = readSource(REL_PATH)
        assertTrue("源码不得内联 Serif 族字面量", !source.contains("Serif"))
        assertTrue("源码不得内联 SansSerif 族字面量", !source.contains("SansSerif"))
    }

    @Test
    fun `sky attribution source resolves family through InkFonts`() {
        val source = readSource(REL_PATH)
        assertTrue("源码必须引用 InkFonts 取族", source.contains("InkFonts."))
    }

    private companion object {
        const val REL_PATH = "io/legado/app/ui/map/globe/astro/ui/SkyAttribution.kt"
    }
}
