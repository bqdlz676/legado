package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 发现分类分页字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * [ExploreShowScreen] 内不再内联平台 Serif / SansSerif 族字面量，族选择一律走
 * [io.legado.app.ui.book.read.ink.InkFonts] 的正文 / 标题 / 无衬线槽位。
 * 本测试以源码文本做负向 + 正向双向守护：
 * ① 目标文件不再出现 FontFamily.Serif / FontFamily.SansSerif 裸族字面量；
 * ② 目标文件引用 InkFonts，经其槽位取族。
 *
 * 注意：sourceRoot 必须声明在所有引用它的属性之前，避免类属性初始化顺序导致 CI 编译翻红。
 */
class ExploreShowFamilyGuardTest {

    // 源码根候选：CI cwd 为仓库根（含 app/src/main/java）；本地模块 cwd 下退化为 src/main/java。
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
    fun `explore show source carries no bare serif or sans family literal`() {
        val source = readSource(RELATIVE_PATH)
        assertTrue("发现分类分页不得内联 FontFamily.Serif 裸族", !source.contains("FontFamily.Serif"))
        assertTrue("发现分类分页不得内联 FontFamily.SansSerif 裸族", !source.contains("FontFamily.SansSerif"))
    }

    @Test
    fun `explore show source resolves family through InkFonts slots`() {
        val source = readSource(RELATIVE_PATH)
        assertTrue("发现分类分页必须经 InkFonts 槽位取族", source.contains("InkFonts."))
    }

    private companion object {
        const val RELATIVE_PATH = "io/legado/app/ui/book/explore/ExploreShowScreen.kt"
    }
}
