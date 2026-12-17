package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * HighlightStylePanel 裸字体族收口守卫（SCREEN-SERIF-151）。
 *
 * 纯 JVM：只起 org.junit 与 java.io.File，不引用 Android / Compose / Assume /
 * robolectric / mockk。把守三条契约：
 *  1. 生产源码文件可读；
 *  2. 不再残留裸 FontFamily.Serif / FontFamily.SansSerif（Monospace 原样保留，本文件无引用）；
 *  3. 已改走 InkFonts 字体槽位。
 *
 * 断言对 helper 返回的源码文本字符串做子串判定，不对 File 句柄直接 contains。
 */
class HighlightStyleFamilyGuardTest {

    /** 源码根：从测试工作目录向上探测含 `app/src/main/java` 的层级；兼容 CI 从仓根或子目录启动，兜底相对路径。 */
    private val sourceRoot: File = run {
        val start = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        generateSequence(start) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/java").isDirectory }
            ?: File("app/src/main/java")
    }

    /** 相对 sourceRoot 的源码路径，不带 `app/src/main/java` 前缀。 */
    private val relPath = "io/legado/app/ui/book/read/HighlightStylePanel.kt"

    /** 读取源码全文；文件缺失直接红，不在空文本上跑后续断言。 */
    private fun sourceText(): String {
        val file = File(sourceRoot, relPath)
        assertTrue("源码文件必须存在: ${file.absolutePath}", file.isFile)
        return file.readText(Charsets.UTF_8)
    }

    @Test
    fun `裸 Serif 与 SansSerif 已全部收口到 InkFonts 槽位`() {
        val text = sourceText()
        assertFalse("不得残留裸 FontFamily.Serif", text.contains("FontFamily.Serif"))
        assertFalse("不得残留裸 FontFamily.SansSerif", text.contains("FontFamily.SansSerif"))
        assertFalse("不得残留裸 Serif 族名", text.contains("Serif"))
        assertFalse("不得残留裸 SansSerif 族名", text.contains("SansSerif"))
        assertTrue("必须引用 InkFonts 字体槽位", text.contains("InkFonts."))
    }
}
