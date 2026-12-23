package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 字体族槽位守卫（SCREEN-SERIF-TOKEN-30）。
 *
 * 登录面板与多选动作条内的裸 `FontFamily.Serif` / `FontFamily.SansSerif`
 * 必须收口到 `InkFonts` 槽位；本测试为纯 JVM 文件文本断言，
 * 仅依赖 junit 与 java.io.File，不触达 Android 运行时。
 */
class LoginSelectionFamilyGuardTest {

    @Test
    fun `login panel and action bar use InkFonts slots`() {
        val sources = listOf(
            "io/legado/app/ui/login/SourceLoginPanel.kt",
            "io/legado/app/ui/components/SelectionActionBar.kt",
        )
        sources.forEach { relative ->
            val source = File(sourceRoot, relative).readText()
            assertTrue("missing InkFonts slot in $relative", source.contains("InkFonts."))
            assertFalse("bare FontFamily.Serif remains in $relative", source.contains("FontFamily.Serif"))
            assertFalse("bare FontFamily.SansSerif remains in $relative", source.contains("FontFamily.SansSerif"))
        }
    }

    // 根解析：本地 IDE 直跑 cwd 可能是 app/ 模块目录，CI cwd 为仓库根（app/src/main/java 在位）。
    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }
}
