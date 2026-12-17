package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 发现页 bento 栅格字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * InkExploreGrid.kt 内不再内联平台裸 Serif / SansSerif 族字面量，族选择一律走
 * [io.legado.app.ui.book.read.ink.InkFonts] 角色槽：分区标题取 composeTitleFamily，
 * 计数小字与空态辅助文案取 composeFamily。
 */
class InkExploreGridFamilyGuardTest {

    @Test
    fun `grid source carries no inline bare family literal`() {
        val source = readSource(RELATIVE_PATH)
        assertTrue("发现页栅格不得内联裸 Serif 族字面量", !source.contains("FontFamily.Serif"))
        assertTrue("发现页栅格不得内联裸 SansSerif 族字面量", !source.contains("FontFamily.SansSerif"))
        assertTrue("发现页栅格不得残留 Serif 字面量", !source.contains("Serif"))
        assertTrue("发现页栅格不得残留 SansSerif 字面量", !source.contains("SansSerif"))
    }

    @Test
    fun `grid source routes family through InkFonts slots`() {
        val source = readSource(RELATIVE_PATH)
        assertTrue("源码必须引用 InkFonts", source.contains("InkFonts."))
        assertTrue("分区标题必须走 composeTitleFamily", source.contains("InkFonts.composeTitleFamily"))
        assertTrue("正文小字必须走 composeFamily", source.contains("InkFonts.composeFamily"))
    }

    // sourceRoot 先于引用它的 readSource 声明；候选兼容本地与 CI（cwd 为仓库根或 app/）
    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private companion object {
        const val RELATIVE_PATH = "io/legado/app/ui/main/explore/InkExploreGrid.kt"
    }
}
