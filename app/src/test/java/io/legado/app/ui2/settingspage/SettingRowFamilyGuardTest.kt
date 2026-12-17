package io.legado.app.ui2.settingspage

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 静态守卫：设置行与 D20 面板共用件不得再写裸系统族字面量，族一律走 InkFonts 槽位。
 *
 * 为什么只读这两件：本单收口的四处裸族名就在 D20PanelCommon.kt 与 SettingRow.kt；
 * 其余文件的族槽收口由各自守卫或后续单覆盖。守卫只读源码文本，不引 android 依赖，纯 JVM 可跑。
 */
class SettingRowFamilyGuardTest {

    @Test
    fun `panel and row sources resolve families through InkFonts slots`() {
        val sources = listOf(
            "io/legado/app/ui/book/read/ink/D20PanelCommon.kt",
            "io/legado/app/ui2/settingspage/view/SettingRow.kt",
        )
        val bannedLiterals = listOf("FontFamily.Serif", "FontFamily.SansSerif")
        sources.forEach { relativePath ->
            val source = File(sourceRoot, relativePath).readText().lines()
                .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
                .joinToString("\n")
            bannedLiterals.forEach { literal ->
                assertFalse(
                    "$relativePath 不得再写裸 $literal，族须取 InkFonts 槽位",
                    source.contains(literal),
                )
            }
            assertTrue(
                "$relativePath 族取值应引用 InkFonts 槽位",
                source.contains("InkFonts."),
            )
        }
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }
}
