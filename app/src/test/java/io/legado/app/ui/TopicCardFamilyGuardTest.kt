package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-198 字体族收口护栏（纯 JVM 静态单测，仅 junit + java.io.File，
 * 不依赖 Android 类 / Assume / robolectric / mockk）。
 *
 * 守卫口径：TopicCard.kt 内不得再出现裸 FontFamily.Serif / SansSerif；
 * 竖排专题标题走 [InkFonts.composeTitleFamily]，预览/次级标签走 [InkFonts.composeFamily]；
 * 本卡未使用等宽族，后续若出现按 composeMonoFamily 口径另立断言。
 */
class TopicCardFamilyGuardTest {

    // sourceRoot 必须声明在引用它的 helper 之前；候选兼容 CI 仓库根与本地模块目录两种 cwd。
    private val sourceRoot: File = sequenceOf(
        File("app/src/main/java"),
        File("src/main/java"),
    ).first { it.isDirectory }

    // 相对 sourceRoot 的落盘路径，不带仓库根前缀。
    private val relPath: String = "io/legado/app/ui/card/TopicCard.kt"

    // helper 统一返回源码字符串；断言只对 String 做，不对 File 直接 .contains。
    private fun readTopicCardSource(): String {
        val source = File(sourceRoot, relPath)
        assertTrue("TopicCard.kt 必须存在于 $relPath", source.isFile)
        return source.readText()
    }

    @Test
    fun `topic card has no bare serif or sansserif family`() {
        val source = readTopicCardSource()
        assertFalse("不得出现裸 FontFamily.Serif", source.contains("FontFamily.Serif"))
        assertFalse("不得出现裸 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
        assertFalse("不得残留裸 FontFamily 类型引用", source.contains("FontFamily."))
    }

    @Test
    fun `topic card fonts route through InkFonts slots`() {
        val source = readTopicCardSource()
        assertTrue("字体族必须收口到 InkFonts 槽位", source.contains("InkFonts."))
        assertTrue("竖排专题标题走标题槽 composeTitleFamily", source.contains("InkFonts.composeTitleFamily"))
        assertTrue("预览/次级标签走正文槽 composeFamily", source.contains("InkFonts.composeFamily"))
    }
}
