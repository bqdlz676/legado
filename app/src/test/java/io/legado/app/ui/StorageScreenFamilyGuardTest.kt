package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 存储与缓存管理页字体族收口守卫（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * SCREEN-SERIF-122：StorageScreen.kt 内裸 FontFamily.Serif / FontFamily.SansSerif 一律收口到
 * InkFonts 槽位（composeTitleFamily / composeFamily / composeSansFamily）。本测试以源码文本做
 * 负向 + 正向双向守护：
 * ① 目标文件不再出现裸 Serif / SansSerif 族字面量；
 * ② 目标文件引用 InkFonts 槽位收口。
 *
 * sourceRoot 候选兼容两种 cwd：CI 检出根 /home/runner/work/legado/legado（app/src/main/java），
 * 以及模块目录直跑（src/main/java）。relPath 相对 sourceRoot 书写，不带 app/src/main/java 前缀，
 * 避免路径翻倍。
 */
class StorageScreenFamilyGuardTest {

    private val source: String by lazy { readSource(REL_PATH) }

    @Test
    fun `target source exists`() {
        assertTrue("目标源码缺失：$REL_PATH", File(sourceRoot, REL_PATH).isFile)
    }

    @Test
    fun `target source carries no bare serif family literal`() {
        assertFalse("存储页不得残留 FontFamily.Serif 裸族", source.contains("FontFamily.Serif"))
    }

    @Test
    fun `target source carries no bare sans serif family literal`() {
        assertFalse("存储页不得残留 FontFamily.SansSerif 裸族", source.contains("FontFamily.SansSerif"))
    }

    @Test
    fun `target source resolves family through InkFonts slots`() {
        assertTrue("存储页族选择必须经 InkFonts 槽位收口", source.contains("InkFonts."))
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
        const val REL_PATH = "io/legado/app/ui/main/storage/StorageScreen.kt"
    }
}
