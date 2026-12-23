package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-70 守卫：Cpc 三屏的裸 FontFamily.Serif / FontFamily.SansSerif
 * 必须收口到 InkFonts 槽位，禁止回落系统族字面量。
 *
 * 纯 JVM 单测：仅 junit + java.io.File，不引用 android.*，不使用 Assume；
 * 源码一律经 readText() 取回 String 后再断言，不对 File 直接调用 contains。
 */
class CpcFamilyGuardTest {

    @Test
    fun `cpc screens route bare serif and sans-serif to InkFonts`() {
        targets.forEach { relPath ->
            val file = File(sourceRoot, relPath)
            assertTrue("missing source file: $relPath", file.isFile)
            val source = sourceOf(relPath)
            assertFalse("$relPath must not use FontFamily.Serif", source.contains("FontFamily.Serif"))
            assertFalse("$relPath must not use FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
            assertTrue("$relPath must reference InkFonts.", source.contains("InkFonts."))
        }
    }

    /** 读源码文本；relPath 相对 sourceRoot，避免前缀在 CI cwd 下翻倍。 */
    private fun sourceOf(relPath: String): String = File(sourceRoot, relPath).readText()

    private val sourceRoot: File by lazy {
        // 兼容仓库根（CI cwd /home/runner/work/legado/legado）与模块目录两种工作目录。
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        val targets = listOf(
            "io/legado/app/ui/tool/cpc/CpcTimelineTab.kt",
            "io/legado/app/ui/tool/cpc/CpcSectionTab.kt",
            "io/legado/app/ui/tool/cpc/CpcActivity.kt",
        )
    }
}
