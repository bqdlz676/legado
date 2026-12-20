package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 人物详情页字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * [io.legado.app.ui.main.PersonDetailActivity] 的 Compose 文本族选择一律走
 * [io.legado.app.ui.book.read.ink.InkFonts] 单源槽位，组件内不再内联平台 Serif /
 * SansSerif 族字面量。本测试以源码文本做负向 + 正向双向守护：
 * ① 源码不再出现内联 FontFamily.Serif / FontFamily.SansSerif；
 * ② 源码引用 InkFonts 取槽位族。
 */
class PersonDetailFamilyGuardTest {

    // sourceRoot 先于所有引用它的属性声明：避免属性初始化顺序导致 must be initialized 翻红（先例 109）。
    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    @Test
    fun `person detail source carries no inline serif sans-serif literal`() {
        val source = readSource(REL_PATHS)
        assertTrue("人物详情页不得内联 FontFamily.Serif", !source.contains("FontFamily.Serif"))
        assertTrue("人物详情页不得内联 FontFamily.SansSerif", !source.contains("FontFamily.SansSerif"))
    }

    @Test
    fun `person detail source resolves family through InkFonts`() {
        val source = readSource(REL_PATHS)
        assertTrue("人物详情页族选择必须走 InkFonts 槽位", source.contains("InkFonts."))
    }

    /** 人物详情已拆 Activity + Components 两件：守卫逐件存在性校验后拼读整屏。 */
    private fun readSource(relatives: List<String>): String = relatives.joinToString("\n") { relative ->
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        file.readText()
    }

    private companion object {
        val REL_PATHS = listOf(
            "io/legado/app/ui/main/PersonDetailActivity.kt",
            "io/legado/app/ui/main/PersonDetailComponents.kt",
        )
    }
}
