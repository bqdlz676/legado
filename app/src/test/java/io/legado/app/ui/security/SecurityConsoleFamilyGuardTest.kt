package io.legado.app.ui.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 字体族槽位收口守卫（纯 JVM 静态单测，不依赖 Android / Compose 运行时，无 Assume 分支）。
 *
 * 安全台屏的字体族必须经 [io.legado.app.ui.book.read.ink.InkFonts] 槽位取用：
 * 主源码内不得再出现裸 `FontFamily.Serif` / `FontFamily.SansSerif` 字面量，
 * 且必须实际引用 `InkFonts.` 槽位。根路径双候选，兼容仓库根 / `app` 子目录两种 CI 起点。
 */
class SecurityConsoleFamilyGuardTest {

    @Test
    fun `security console screen uses InkFonts slots not bare font family literals`() {
        val source = File(sourceRoot, targetPath).readText()
        assertFalse("主源码不得保留裸 FontFamily.Serif 字面量", source.contains("FontFamily.Serif"))
        assertFalse("主源码不得保留裸 FontFamily.SansSerif 字面量", source.contains("FontFamily.SansSerif"))
        assertTrue("主源码必须经 InkFonts 槽位取用字体族", source.contains("InkFonts."))
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        const val targetPath = "io/legado/app/ui/security/SecurityConsoleScreen.kt"
    }
}
