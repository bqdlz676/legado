package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 守卫：HighlightStylePanel 与 ImportAutoTaskDialog 的裸字体族已收口到 InkFonts 槽位。
 *
 * 纯 JVM 测试：仅 junit + java.io.File，不引 android、不引 Compose、不使用 Assume。
 * 根解析候选须含 `app/src/main/java`，兼容本地 cwd 仓库根与 CI cwd `/home/runner/work/legado/legado`。
 */
class HighlightStyleAutoTaskFamilyGuardTest {

    private companion object {
        val targetFiles = listOf(
            "io/legado/app/ui/book/read/HighlightStylePanel.kt",
            "io/legado/app/ui/autoTask/ImportAutoTaskDialog.kt",
        )
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    /**
     * 返回目标文件的源码字符串；断言作用于该 String。
     * 严禁对 java.io.File 直接调 `.contains(...)`。
     */
    private fun sourceOf(relativePath: String): String {
        val file = File(sourceRoot, relativePath)
        assertTrue("missing source file: $relativePath", file.isFile)
        return file.readText()
    }

    @Test
    fun `bare serif and sans families are routed to InkFonts slots`() {
        targetFiles.forEach { relative ->
            val source = sourceOf(relative)
            assertFalse("$relative must not reference FontFamily.Serif", source.contains("FontFamily.Serif"))
            assertFalse("$relative must not reference FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
            assertTrue("$relative must reference InkFonts slot", source.contains("InkFonts."))
        }
    }

    @Test
    fun `residual bare FontFamily import is removed`() {
        // 收口后全文不再引用 FontFamily 类型，旧 import 必须已删，避免未用 import 告警。
        targetFiles.forEach { relative ->
            val source = sourceOf(relative)
            assertFalse(
                "$relative must not import androidx.compose.ui.text.font.FontFamily",
                source.contains("import androidx.compose.ui.text.font.FontFamily"),
            )
        }
    }
}
