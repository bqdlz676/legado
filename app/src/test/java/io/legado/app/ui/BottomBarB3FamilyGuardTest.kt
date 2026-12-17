package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-91 守卫：底部栏皮肤两屏 + B3 设置屏的裸 `FontFamily.Serif` /
 * `FontFamily.SansSerif` 必须收口到 InkFonts 槽位。纯 JVM：仅读源码文本，
 * 不引用 android.*，不使用 Assume；helper 返回 String（readText），不对 File 直接 contains。
 */
class BottomBarB3FamilyGuardTest {

    @Test
    fun `bare serif and sans family resolved to ink fonts slots`() {
        targets.forEach { rel ->
            val file = File(sourceRoot, rel)
            assertTrue("missing target file: $rel", file.isFile)
            val source = readSource(rel)
            assertFalse("bare FontFamily.Serif still present in $rel", source.contains("FontFamily.Serif"))
            assertFalse("bare FontFamily.SansSerif still present in $rel", source.contains("FontFamily.SansSerif"))
            assertTrue("InkFonts slot reference missing in $rel", source.contains("InkFonts."))
        }
    }

    private fun readSource(rel: String): String = File(sourceRoot, rel).readText()

    private val sourceRoot: File by lazy {
        // 候选顺序兼容模块内运行（src/main/java）与 CI 仓库根运行（app/src/main/java）；
        // relPath 相对 sourceRoot 写，避免前缀翻倍。
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        val targets = listOf(
            "io/legado/app/ui/config/BottomBarSkinActivity.kt",
            "io/legado/app/ui/config/BottomBarSkinAssignActivity.kt",
            "io/legado/app/ui/config/b3/B3SettingScreen.kt",
        )
    }
}
