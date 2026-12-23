package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 高亮样式面板字体族收口守卫（纯 JVM 源码字符串断言）：
 *  1. 不得残留裸 FontFamily.Serif / FontFamily.SansSerif；
 *  2. 不得残留裸 `Serif` / `SansSerif` 族名；
 *  3. 已改走 InkFonts 字体槽位。
 *
 * 断言对 helper 返回的源码文本字符串做子串判定，不对 File 句柄直接 contains。
 *
 * 〔工作目录兜底〕Gradle 单测 JVM 的 user.dir 可能是仓库根，也可能是 app 模块目录（CI 实测为 app/）。
 * 从 user.dir 逐级上溯找含 `app/src/main/java` 的仓库根；relPath 写仓库根相对全路径，避免前缀翻倍。
 */
class HighlightStyleFamilyGuardTest {

    /** 仓库根：从 user.dir 逐级上溯，找含 app/src/main/java 的目录；找不到回退当前目录。 */
    private val sourceRoot: File = run {
        val cwd = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        generateSequence(cwd) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/java").isDirectory }
            ?: File(".")
    }

    /** 相对仓库根的源码路径。 */
    private val relPath = "app/src/main/java/io/legado/app/ui/book/read/HighlightStylePanel.kt"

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
        assertTrue("必须引用 InkFonts 槽位", text.contains("InkFonts."))
    }
}
