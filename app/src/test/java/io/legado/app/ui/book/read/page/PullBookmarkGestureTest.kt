package io.legado.app.ui.book.read.page

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PullBookmarkGestureTest {

    @Test
    fun `bookmark pull distance preserves the old default and accepts overrides`() {
        assertEquals(48, resolvePullBookmarkDistance(0, 8))
        assertEquals(48, resolvePullBookmarkDistance(-1, 8))
        assertEquals(96, resolvePullBookmarkDistance(96, 8))

        val readView = source("app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt")
        val preferences = source("app/src/main/res/xml/pref_config_read.xml")
        assertTrue(readView.contains("AppConfig.pullBookmarkDistance"))
        assertTrue(preferences.contains("android:key=\"pullBookmarkDistance\""))
        // 旧 MoreConfigDialog 拉拽距离偏好读写入口随 08fd6668b 删除；新壳无距离偏好配置项（缺口 C-拉拽距离偏好入口）。
    }

    @Test
    fun `bookmark pull moves the page with bounded resistance and rebounds`() {
        assertEquals(0f, resolvePullBookmarkPageOffset(-20f, 1000), 0.001f)
        assertEquals(50f, resolvePullBookmarkPageOffset(100f, 1000), 0.001f)
        assertEquals(350f, resolvePullBookmarkPageOffset(1000f, 1000), 0.001f)

        val readView = source("app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt")
        val move = readView.substringAfter("MotionEvent.ACTION_MOVE ->")
            .substringBefore("MotionEvent.ACTION_UP ->")
        assertTrue(move.contains("setPullBookmarkPageOffset("))
        assertTrue(readView.contains("ValueAnimator.ofFloat(startOffset, 0f)"))
        val pointerChange = readView.substringAfter("//在多点触控时")
            .substringBefore("when (event.actionMasked)")
        assertTrue(pointerChange.contains("resetPullBookmarkGesture(animatePage = false)"))
        assertTrue(pointerChange.indexOf("resetPullBookmarkGesture") <
                pointerChange.indexOf("pageDelegate?.onTouch(event)"))

        val pageOffset = readView.substringAfter("private fun setPullBookmarkPageOffset")
            .substringBefore("fun cancelSelect")
        assertTrue(pageOffset.contains("curPage.translationY = offset"))
        assertFalse(pageOffset.contains("callBack"))
    }

    @Test
    fun `bookmark pull exposes an opaque reader background`() {
        val readView = source("app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt")
        val upBg = readView.substringAfter("fun upBg()")
            .substringBefore("fun upBgAlpha()")

        assertTrue(upBg.contains("setBackground(InkPaperDrawable(ReadBookConfig.bgMeanColor))"))
    }

    @Test
    fun `only downward vertical pulls are consumed`() {
        assertEquals(
            PullBookmarkGestureState.NONE,
            classifyPullBookmarkGesture(0f, -80f, 8, 48),
        )
        assertEquals(
            PullBookmarkGestureState.NONE,
            classifyPullBookmarkGesture(80f, 40f, 8, 48),
        )
        assertEquals(
            PullBookmarkGestureState.PULLING,
            classifyPullBookmarkGesture(4f, 24f, 8, 48),
        )
        assertEquals(
            PullBookmarkGestureState.READY,
            classifyPullBookmarkGesture(4f, 48f, 8, 48),
        )
    }

    @Test
    fun `release position decides whether bookmark is toggled`() {
        val actionUp = source("app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt")
            .substringAfter("MotionEvent.ACTION_UP ->")
            .substringBefore("MotionEvent.ACTION_CANCEL ->")

        assertTrue(actionUp.contains("classifyPullBookmarkGesture("))
        assertTrue(actionUp.contains("event.x - startX"))
        assertTrue(actionUp.contains("event.y - startY"))
        assertTrue(actionUp.contains("pullBookmarkDistance"))
        assertTrue(actionUp.contains(") == PullBookmarkGestureState.READY"))
        assertFalse(actionUp.contains("pullBookmarkState == PullBookmarkGestureState.READY"))
    }

    // 已退役四例（旧 ReadBookActivity 书签动作 / 指示接线随 08fd6668b 删除，新壳书签指示未挂）：
    //  1. `bookmark actions use the metadata-bearing current page`
    //     → 旧 toggleBookmark 取带元数据当前页（curPage.textPage / getPageByReadPos）+ bookmarkToggleMutex 互斥锁。
    //  2. `bookmark toggle remains pending until confirmation finishes`
    //     → 旧 bookmarkTogglePending 防重入 + 确认对话框 onDismiss/okButton 复位。
    //  3. `bookmark indicator refresh waits for page content update`
    //     → 旧 pageChanged 先 handler.post 再 upBookmarkIndicator 的刷新时序。
    //  4. `bookmark indicator follows the animated page in both header modes`
    //     → 旧 PageView/布局 view_book_page.xml 书签指示在头部/正文两模式的尺寸、位移、无障碍，
    //       以及样式刷新后 upBookmarkIndicator 回源；新壳书签指示需另立 Compose 实现（缺口 C-书签指示跟随动画页）。
    // PageView 内部书签指示显隐与几何口径仍存活，其纯函数断言保留下一例。

    @Test
    fun `bookmark indicator keeps the existing header line metrics`() {
        assertEquals(20, BookmarkIndicatorGeometry.marginRight(12, 12, 4))
        assertEquals(-4, BookmarkIndicatorGeometry.marginRight(0, 0, 4))
        assertEquals(6, BookmarkIndicatorGeometry.top(30, 28, 4, 0))
        assertEquals(8, BookmarkIndicatorGeometry.top(10, 32, 4, 8))

        val pageView = source("app/src/main/java/io/legado/app/ui/book/read/page/PageView.kt")
        val indicator = pageView.substringAfter("if (bookmarkIndicatorVisible)")
            .substringBefore("return@forEach")
        assertTrue(indicator.contains("view.setTextIfNotEqual(\" \")"))
        assertFalse(indicator.contains("setCompoundDrawablesRelative"))
        assertFalse(pageView.contains("BookmarkIndicatorSpan"))
    }

    @Test
    fun `long press clears pull candidate before selecting text`() {
        val source = source("app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt")
        val selection = source.substringAfter("curPage.longPress(startX, startY)")
            .substringBefore("val startPos = textPos.copy()")
        assertTrue(selection.contains("resetPullBookmarkGesture()"))
    }

    @Test
    fun `text selection magnifier follows drags and always dismisses`() {
        val readView = source("app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt")
        val magnifier = readView.substringAfter("fun showTextMagnifier(x: Float, y: Float)")
            .substringBefore("private fun selectMoveAtRaw")
        assertTrue(magnifier.contains("Build.VERSION.SDK_INT < Build.VERSION_CODES.P"))
        assertTrue(magnifier.contains("SelectionMagnifierApi28(this)"))
        assertTrue(readView.replace("\r\n", "\n").contains(
            "@RequiresApi(Build.VERSION_CODES.P)\n" +
                "    private class SelectionMagnifierApi28"
        ))

        val handleMove = readView.substringAfter("private fun selectMoveAtRaw")
            .substringBefore("fun selectStartMoveAtRaw")
        assertTrue(handleMove.contains("val localX = x - locationOnScreen[0]"))
        assertTrue(handleMove.contains("val localY = y - locationOnScreen[1]"))
        assertTrue(handleMove.contains("curPage.selectStartMove(localX, localY)"))
        assertTrue(handleMove.contains("curPage.selectEndMove(localX, localY)"))
        assertTrue(handleMove.contains("showTextMagnifier(localX, localY)"))
        val dismiss = readView.substringAfter("fun dismissTextMagnifier()")
            .substringBefore("fun onDestroy()")
        assertTrue(dismiss.contains("Build.VERSION.SDK_INT >= Build.VERSION_CODES.P"))

        val touch = readView.substringAfter("override fun onTouchEvent")
            .substringBefore("private fun resetPullBookmarkGesture")
        assertTrue(touch.substringAfter("MotionEvent.ACTION_MOVE ->")
            .substringBefore("MotionEvent.ACTION_UP ->")
            .contains("showTextMagnifier(event.x, event.y)"))
        assertTrue(touch.substringAfter("MotionEvent.ACTION_UP ->")
            .substringBefore("MotionEvent.ACTION_CANCEL ->")
            .contains("dismissTextMagnifier()"))
        assertTrue(touch.substringAfter("MotionEvent.ACTION_CANCEL ->")
            .contains("dismissTextMagnifier()"))
        assertTrue(readView.substringAfter("fun cancelSelect")
            .substringBefore("fun upStatusBar")
            .contains("dismissTextMagnifier()"))
        assertTrue(readView.substringAfter("fun onDestroy()")
            .substringBefore("fun fillPage")
            .contains("dismissTextMagnifier()"))

        // 旧 Activity 选区手柄拖动 selectStartMoveAtRaw/selectEndMoveAtRaw、松手关放大镜、
        // resetReverseCursor、showTextActionMenu 的视图接线随 08fd6668b 删除；新壳选区手柄未挂接
        // （缺口 D-选区放大镜手柄接线）。ReadView 放大镜显示/关闭路径断言保留在上。
    }

    private fun source(relativePath: String): String {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        val root = generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
        return File(root, relativePath).readText()
    }
}
