package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-149 守卫单测（纯 JVM，仅 junit + java.io.File，不引 Android / Compose / robolectric / mockk）。
 *
 * 钉住 [CacheScreen.kt] 裸字体族收口：
 *  - 不得残留 FontFamily.Serif / FontFamily.SansSerif；
 *  - 族槽必须走 InkFonts 门面三槽（composeFamily / composeSansFamily / composeTitleFamily）；
 *  - 源文件相对 sourceRoot 定位，候选 cwd 兼容本地与 CI。
 */
class CacheFamilyGuardTest {

    // sourceRoot 先于引用它的读取 helper 声明（Kotlin 属性初始化顺序约束）。
    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private fun readSource(relPath: String): String = File(sourceRoot, relPath).readText()

    @Test
    fun `cache screen has no bare serif or sans serif and uses InkFonts slots`() {
        val relPath = "io/legado/app/ui/book/cache/CacheScreen.kt"
        val file = File(sourceRoot, relPath)
        assertTrue("source file missing: $relPath", file.exists())

        val source = readSource(relPath)
        assertFalse("bare FontFamily.Serif must be replaced", source.contains("FontFamily.Serif"))
        assertFalse("bare FontFamily.SansSerif must be replaced", source.contains("FontFamily.SansSerif"))
        assertTrue("font family slot must route through InkFonts", source.contains("InkFonts."))
    }
}
