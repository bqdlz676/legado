package io.legado.app.ui.card

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 静态守卫：设置行卡片不得再写裸系统族字面量，族一律走 InkFonts 槽位。
 *
 * 为什么只读本卡：本单收口的裸族名就在 SettingRowCard.kt 私有 VerticalText；
 * 其余卡片族槽收口由各自守卫或后续单覆盖。守卫只读源码文本，不引 android 依赖，纯 JVM 可跑。
 */
class SettingRowFamilyGuardTest {

    @Test
    fun `setting row card source resolves title family through InkFonts slot`() {
        val relativePath = "io/legado/app/ui/card/SettingRowCard.kt"
        val source = File(sourceRoot, relativePath).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val bannedLiterals = listOf("FontFamily.Serif", "FontFamily.SansSerif")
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

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }
}
