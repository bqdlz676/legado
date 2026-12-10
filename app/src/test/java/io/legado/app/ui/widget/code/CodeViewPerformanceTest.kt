package io.legado.app.ui.widget.code

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 代码编辑器性能与边界收口单测（纯 JVM，只读源码文本，不实例化 View）。
 *
 * 覆盖：高亮长度阈值谓词边界、选区可见偏移纯函数等值比对；
 * 按键分发与遗留 adapter API 为源码静态反证，contains 接线契约保留原形态。
 */
class CodeViewPerformanceTest {

    @Test
    fun `syntax highlighting stays within the existing text limit`() {
        assertFalse(isCodeHighlightSupported(0))
        assertEquals(true, isCodeHighlightSupported(1))
        assertEquals(true, isCodeHighlightSupported(MAX_CODE_HIGHLIGHT_LENGTH))
        assertFalse(isCodeHighlightSupported(MAX_CODE_HIGHLIGHT_LENGTH + 1))
    }

    @Test
    fun `navigation keys stay inside the code editor`() {
        val codeView = File(
            repositoryRoot(),
            "app/src/main/java/io/legado/app/ui/widget/code/CodeView.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
            .substringAfter("override fun dispatchKeyEvent")
            .substringBefore("override fun showDropDown")

        assertTrue(codeView.contains("if (super.dispatchKeyEvent(event)) return true"))
        assertTrue(codeView.contains("KeyEvent.KEYCODE_PAGE_UP"))
        assertTrue(codeView.contains("KeyEvent.KEYCODE_PAGE_DOWN"))
        assertTrue(codeView.contains("KeyEvent.KEYCODE_MOVE_HOME"))
        assertTrue(codeView.contains("KeyEvent.KEYCODE_MOVE_END"))
    }

    @Test
    fun `selection visibility follows the endpoint that changed`() {
        assertEquals(8, selectionVisibilityOffset(4, 4, 4, 8))
        assertEquals(2, selectionVisibilityOffset(4, 8, 2, 8))
        assertEquals(10, selectionVisibilityOffset(2, 8, 2, 10))
        assertEquals(6, selectionVisibilityOffset(2, 8, 6, 8))
        assertEquals(8, selectionVisibilityOffset(4, 10, 2, 8))
        assertEquals(8, selectionVisibilityOffset(-1, -1, 2, 8))
        assertEquals(7, selectionVisibilityOffset(7, 7, 7, 7))
        assertNull(selectionVisibilityOffset(2, 8, -1, -1))
    }

    @Test
    fun `dead diff adapter APIs and orphan layout stay removed`() {
        val root = repositoryRoot()
        val codeView = File(
            root,
            "app/src/main/java/io/legado/app/ui/widget/code/CodeView.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val adapter = File(
            root,
            "app/src/main/java/io/legado/app/base/adapter/DiffRecyclerAdapter.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertFalse(codeView.contains("val s = editable.toString()"))
        assertFalse(File(root, "app/src/main/res/layout/view_refresh_recycler.xml").exists())
        assertFalse(adapter.contains("fun setItem(position: Int, item: ITEM)"))
        assertFalse(adapter.contains("fun updateItem(item: ITEM)"))
        assertFalse(adapter.contains("fun updateItem(position: Int, payload: Any)"))
        assertTrue(adapter.contains("fun updateItems("))
    }

    private fun repositoryRoot(): File {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        return generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }
}
