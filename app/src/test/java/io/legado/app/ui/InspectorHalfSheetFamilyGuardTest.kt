package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 字体槽位机械护栏（纯 JVM 静态单测，不依赖 Android 资源 / Compose 运行时）。
 *
 * 契约：InspectorSheets 与 InkHalfSheet 内裸 FontFamily.Serif / SansSerif 必须收口到
 * [io.legado.app.ui.book.read.ink.InkFonts] 槽位（composeTitleFamily / composeFamily /
 * composeSansFamily）；FontFamily.Monospace 等其他族不在本护栏范围，原样保留。
 *
 * 根解析：CI cwd 为仓库根（/home/runner/work/legado/legado），源码在 app/src/main/java；
 * src/main/java 仅作本地旧布局兜底候选。
 */
class InspectorHalfSheetFamilyGuardTest {

    @Test
    fun `inspector and half sheet have no bare Serif or SansSerif family`() {
        targetFiles.forEach { rel ->
            val src = sourceOf(rel)
            assertFalse("$rel 残留裸 FontFamily.Serif", src.contains("FontFamily.Serif"))
            assertFalse("$rel 残留裸 FontFamily.SansSerif", src.contains("FontFamily.SansSerif"))
            assertTrue("$rel 未接入 InkFonts 槽位", src.contains("InkFonts."))
            assertTrue("$rel 缺少 InkFonts import", src.contains("import io.legado.app.ui.book.read.ink.InkFonts"))
        }
    }

    /** helper 必须返回源码字符串：断言只作用于 String，禁止对 java.io.File 直接调 contains。 */
    private fun sourceOf(rel: String): String {
        val file = File(sourceRoot, rel)
        assertTrue("源码文件不存在：$rel", file.exists())
        return file.readText()
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        val targetFiles = listOf(
            "io/legado/app/ui/config/inspector/InspectorSheets.kt",
            "io/legado/app/ui/components/InkHalfSheet.kt",
        )
    }
}
