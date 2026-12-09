package io.legado.app.ui.book.read.page

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PageDragGestureCancelTest {

    @Test
    fun `content refresh keeps an in-progress page drag`() {
        // 旧 Activity upContent/upContentAwait 调 cancelTouchGesturesOnContentUpdate() 的宿主接线随
        // 08fd6668b 删除；新壳正文面未挂 ReadView，拖动中不取消翻页手势的回调桥待补（缺口 E-刷新手势保留桥接）。
        // 此处回证 ReadView 存活的手势保留口径。
        val readView = source("app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt")
        assertTrue(
            readView.contains(
                "private val isPageDragging: Boolean get() = " +
                    "pressDown && pageDelegate?.isMoved == true"
            )
        )
        val onContentUpdate = readView.substringAfter("fun cancelTouchGesturesOnContentUpdate()")
            .substringBefore("internal fun cancelNonPdfGestures()")
        assertOrder(onContentUpdate, "if (isPageDragging) return", "cancelTouchGestures()")
    }

    @Test
    fun `hard gesture cancel releases a page drag before dropping the touch`() {
        val readView = source("app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt")
        val cancel = readView.substringAfter("internal fun cancelNonPdfGestures()")
            .substringBefore("private fun resetPullBookmarkGesture")
        assertOrder(
            cancel,
            "if (isPageDragging)",
            "pageDelegate?.isCancel = true",
            "pageDelegate?.abortAnim()",
            "invalidate()",
            "pressDown = false",
        )

        // 旧 Activity keyPage 先 cancelTouchGestures() 再 keyTurnPage(direction) 的翻页桥随 08fd6668b 删除；
        // 新壳翻页走 ReadBook.moveToNext/PrevPage/Chapter，无独立手势取消桥（缺口 E-硬手势取消翻页桥接）。
    }

    private fun assertOrder(source: String, vararg expected: String) {
        var previous = -1
        expected.forEach { text ->
            val next = source.indexOf(text, previous + 1)
            assertTrue("Missing or out of order: $text", next > previous)
            previous = next
        }
    }

    private fun source(relativePath: String): String {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        val root = generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
        return File(root, relativePath).readText().replace("\r\n", "\n")
    }
}
