package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 对照阅读入口就绪态纯逻辑单测（COMPARE-OVERLAY 批次）：overlay 已建成，入口可进入，
 * 待补依赖清单清空；面板回调非空并装配双列宿主。
 */
class InkCompareEntryStateTest {

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .firstOrNull { it.isDirectory } ?: File("app/src/main/java")
    }

    private fun source(rel: String): String = File(sourceRoot, rel).readText()

    /** 剥离 KDoc / 注释行，避免文档面提到类型名造成恒真。 */
    private fun codeLines(src: String): List<String> =
        src.lines().filterNot {
            it.trimStart().startsWith("//") || it.trimStart().startsWith("*")
        }

    @Test
    fun `入口就绪可进入且文案不变`() {
        assertTrue(InkCompareEntryState.AVAILABLE)
        assertTrue(InkCompareEntryState.available)
        assertEquals("对照阅读", InkCompareEntryState.entryLabel)
    }

    @Test
    fun `待补依赖清单已清空`() {
        assertTrue(InkCompareEntryState.describePending().isEmpty())
        assertTrue(InkCompareEntryState.disabledCopy.isNotBlank())
    }

    @Test
    fun `面板回调非空并装配对照双列宿主`() {
        val lines = codeLines(
            source("io/legado/app/ui/book/read/ink/D20CompareEntryPanel.kt"),
        )
        assertTrue("面板装配 CompareOverlayHost", lines.any { it.contains("CompareOverlayHost()") })
        assertTrue("点击展开对照面板", lines.any { it.contains("expanded = true") })
        assertTrue("入口随 available 开合", lines.any { it.contains("state.available") })
        // 回调不得留空壳：不得仍是 onClick 空 lambda。
        assertFalse(lines.any { it.contains("onClick = { }") })
    }
}
