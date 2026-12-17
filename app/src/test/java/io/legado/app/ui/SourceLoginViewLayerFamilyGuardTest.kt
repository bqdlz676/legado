package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-111 守卫：SourceLoginPanel 与 ViewLayerBars 两文件的裸系统族
 * （FontFamily.Serif / FontFamily.SansSerif）必须收口到 InkFonts 门面槽位。
 *
 * 纯 JVM：仅 junit + java.io.File；不引 android.* / Assume / robolectric / mockk。
 * sourceRoot 兼容本地模块 cwd（src/main/java）与 CI cwd（app/src/main/java）。
 */
class SourceLoginViewLayerFamilyGuardTest {

    @Test
    fun `login panel is routed to ink font slots`() {
        val text = sourceText(
            "io/legado/app/ui/login/SourceLoginPanel.kt"
        )
        // 裸 Serif / SansSerif 不得残留；禁把原 Serif 塞进 sans 槽。
        assertFalse("SourceLoginPanel.kt must not keep FontFamily.Serif", text.contains("FontFamily.Serif"))
        assertFalse("SourceLoginPanel.kt must not keep FontFamily.SansSerif", text.contains("FontFamily.SansSerif"))
        assertTrue("SourceLoginPanel.kt must reference InkFonts.", text.contains("InkFonts."))
    }

    @Test
    fun `view layer bars are routed to ink font slots`() {
        val text = sourceText(
            "io/legado/app/ui/components/viewlayer/ViewLayerBars.kt"
        )
        assertFalse("ViewLayerBars.kt must not keep FontFamily.Serif", text.contains("FontFamily.Serif"))
        assertFalse("ViewLayerBars.kt must not keep FontFamily.SansSerif", text.contains("FontFamily.SansSerif"))
        assertTrue("ViewLayerBars.kt must reference InkFonts.", text.contains("InkFonts."))
    }

    /** 读取相对 sourceRoot 的源文件全文；helper 返回 String，禁止对 File 直接 contains。 */
    private fun sourceText(relPath: String): String {
        val file = File(sourceRoot, relPath)
        assertTrue("missing source file: $relPath", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }
}
