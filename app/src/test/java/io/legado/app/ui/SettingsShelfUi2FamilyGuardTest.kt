package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-96 字体族槽位收口守卫（纯 JVM 静态源码断言，不依赖 Android / Compose 运行时）。
 *
 * 契约：SettingsList.kt / ShelfSpine.kt / SettingRow.kt 三处裸字体族已收口到
 * `io.legado.app.ui.book.read.ink.InkFonts` 槽位（composeTitleFamily / composeFamily /
 * composeSansFamily），源码中不得再留 `FontFamily.Serif` / `FontFamily.SansSerif` 裸表达式；
 * `FontFamily.Monospace` 等其他族不在本单范围，原样保留。
 *
 * 根解析兼容两种 cwd：本地工程根（`app/src/main/java`）与 CI runner 工作目录
 * （`/home/runner/work/legado/legado`，同样以 `app/src/main/java` 为候选）；裸跑在 app 模块内时
 * 兜底 `src/main/java`。helper 一律返回源码字符串，断言只作用于 String，不直接对 File 调 contains。
 */
class SettingsShelfUi2FamilyGuardTest {

    private val sourceRoot: File by lazy {
        sequenceOf(
            File("app/src/main/java"),
            File("/home/runner/work/legado/legado/app/src/main/java"),
            File("src/main/java"),
        ).first { it.isDirectory }
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码文件必须存在: $relative", file.isFile)
        return file.readText()
    }

    private val settingsList: String
        get() = readSource("io/legado/app/ui2/settingspage/view/SettingsList.kt")

    private val shelfSpine: String
        get() = readSource("io/legado/app/ui2/shelfpage/view/ShelfSpine.kt")

    private val settingRow: String
        get() = readSource("io/legado/app/ui2/settingspage/view/SettingRow.kt")

    @Test
    fun `settings shelf ui2 route bare serif and sans families through InkFonts slots`() {
        listOf(settingsList, shelfSpine, settingRow).forEach { source ->
            assertFalse("不得残留 FontFamily.Serif 裸表达式", source.contains("FontFamily.Serif"))
            assertFalse("不得残留 FontFamily.SansSerif 裸表达式", source.contains("FontFamily.SansSerif"))
            assertTrue("必须引用 InkFonts 槽位", source.contains("InkFonts."))
        }
    }

    @Test
    fun `referenced InkFonts slots are the contracted compose getters`() {
        listOf(settingsList, shelfSpine, settingRow).forEach { source ->
            assertTrue(
                "必须引用契约槽位之一（composeTitleFamily / composeFamily / composeSansFamily）",
                source.contains("InkFonts.composeTitleFamily")
                    || source.contains("InkFonts.composeFamily")
                    || source.contains("InkFonts.composeSansFamily"),
            )
        }
    }
}
