package io.legado.app.ui.book.read.page

import io.legado.app.constant.PreferKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 下拉书签手势单测。
 *
 * 断言分层（A9 弱断言整改口径）：
 *  - 行为断言：对生产件已抽出的 internal 纯函数（[resolvePullBookmarkDistance]、
 *  [resolvePullBookmarkPageOffset]、[classifyPullBookmarkGesture]、BookmarkIndicatorGeometry）
 *  的返回值 / 状态做等值断言；
 *  - 源码文本守卫（降级兜底）：绑定 MotionEvent / View / 生命周期 / 协程锁 / 资源 XML /
 *    PageDelegate 画布的接线，纯 JVM 单测无可测缝；下列 `source(...).contains(...)` 仅作
 *    编译期存在性兜底，不验行为与可达性，行为核验归仪器化 / 真机 / 资源对账。
 */
class PullBookmarkGestureTest {

    /**
     * 下拉距离：纯规则断言——配置值 > 0 透传；非正值回落触摸滑动阈值的 6 倍。
     *
     * 源码文本守卫降级理由：ReadView 取值委托 AppConfig、MoreConfigDialog 偏好分支写入、
     * pref_config_read.xml 键位属 SharedPreferences / PreferenceFragment 接线，纯 JVM 不可
     * 构造；本件仅保留「XML 键值与 [PreferKey.pullBookmarkDistance] 常量同值」的常量对账，
     * 其余偏好接线由仪器化测试 / UI 复核。
     */
    @Test
    fun `bookmark pull distance preserves the old default and accepts overrides`() {
        // 行为断言：回落值 = 触摸阈值 × 6（0 / 负值 / Int.MIN_VALUE 同回落）；正值原样透传。
        assertEquals(8 * 6, resolvePullBookmarkDistance(0, 8))
        assertEquals(8 * 6, resolvePullBookmarkDistance(-1, 8))
        assertEquals(8 * 6, resolvePullBookmarkDistance(Int.MIN_VALUE, 8))
        assertEquals(1, resolvePullBookmarkDistance(1, 8))
        assertEquals(96, resolvePullBookmarkDistance(96, 8))

        // 降级兜底（源码文本守卫）：XML 注册键必须与 PreferKey.pullBookmarkDistance 常量同值，防键名漂移。
        val preferences = source("app/src/main/res/xml/pref_config_read.xml")
        assertTrue(preferences.contains("android:key=\"${PreferKey.pullBookmarkDistance}\""))
    }

    /**
     * 下拉位移：纯规则断言——半速跟随，结果夹在 [0, 页高 × 0.35]。
     *
     * 源码文本守卫降级理由：ACTION_MOVE 内调用 setPullBookmarkPageOffset、多点触控先
     * resetPullBookmarkGesture 再转 delegate、回弹 ValueAnimator、translationY 落地均为
     * View / 动画 / 触摸事件接线，依赖 MotionEvent 与 View 状态，纯 JVM 不可构造；
     * 回调入参序列与动画回弹归仪器化 / 真机复核，本件不保留该批源码子串守卫。
     */
    @Test
    fun `bookmark pull moves the page with bounded resistance and rebounds`() {
        // 行为断言：负位移归零；零位移归零；正位移半速；超页高 35% 封顶；零高页结果为 0。
        assertEquals(0f, resolvePullBookmarkPageOffset(-20f, 1000), 0.001f)
        assertEquals(0f, resolvePullBookmarkPageOffset(0f, 1000), 0.001f)
        assertEquals(50f, resolvePullBookmarkPageOffset(100f, 1000), 0.001f)
        assertEquals(350f, resolvePullBookmarkPageOffset(1000f, 1000), 0.001f)
        assertEquals(0f, resolvePullBookmarkPageOffset(100f, 0), 0.001f)
    }

    @Test
    fun `bookmark pull exposes an opaque reader background`() {
        val readView = source("app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt")
        val upBg = readView.substringAfter("fun upBg()")
            .substringBefore("fun upBgAlpha()")

        // X81：纸面底色取当前预设纸色，预设缺省回落既有配置底色；InkPaperDrawable 仍以实色装配，
        // 下层不透出。断言对齐现实现（旧快照里的直传 bgMeanColor 写法已被预设纸色接管）。
        assertTrue(upBg.contains("val paperColor = ReaderColorPresetState.paperColor()"))
        assertTrue(upBg.contains("InkPaperDrawable(paperColor ?: ReadBookConfig.bgMeanColor)"))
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

    /**
     * 抬手决策：仅 [PullBookmarkGestureState.READY] 触发翻书签到；NONE / PULLING 不触发。
     *
     * 源码文本守卫降级理由：ACTION_UP 分支读取 event.x - startX / event.y - startY、
     * pullBookmarkDistance 并与 READY 比较属触摸事件接线；是否真正接到
     * callBack.toggleBookmark() 由仪器化 / 真机复核，本件不保留 UP 段子串守卫。
     */
    @Test
    fun `release position decides whether bookmark is toggled`() {
        fun shouldToggle(state: PullBookmarkGestureState): Boolean =
            state == PullBookmarkGestureState.READY

        // 行为断言：向上 / 横向占优 / 未越阈值 / 途中态均不触发；达到及超过触发距离才触发。
        assertFalse(shouldToggle(classifyPullBookmarkGesture(0f, -80f, 8, 48)))
        assertFalse(shouldToggle(classifyPullBookmarkGesture(80f, 40f, 8, 48)))
        assertFalse(shouldToggle(classifyPullBookmarkGesture(0f, 4f, 8, 48)))
        assertFalse(shouldToggle(classifyPullBookmarkGesture(4f, 24f, 8, 48)))
        assertTrue(shouldToggle(classifyPullBookmarkGesture(4f, 48f, 8, 48)))
        assertTrue(shouldToggle(classifyPullBookmarkGesture(4f, 60f, 8, 48)))
    }

    /**
     * 书签取页：段落模式取章节定位页，否则取视图当前 textPage（带章节元数据）。
     *
     * 源码文本守卫降级理由：取页表达式同时依赖 ReadBook.curTextChapter / durChapterPos、
     * View 绑定 readView.curPage.textPage 与段落模式开关，页面模型与 View 绑定不在
     * 纯 JVM 可测面；生产件当前未抽出独立取页纯函数，下列 contains 仅作编译期存在性兜底，
     * 不验取页行为；取页元数据正确性归仪器化测试 / 真机复核。
     */
    @Test
    fun `bookmark actions use the metadata-bearing current page`() {
        // —— 降级兜底：取页 / 锁接线（源码文本守卫，不验行为）——
        val source = bookmarkSource()
        val toggleBookmark = source.substringAfter("fun toggleBookmark()")
            .substringBefore("private suspend fun deleteBookmarks")
        assertTrue(toggleBookmark.contains("else activity.readView.curPage.textPage"))
        assertTrue(toggleBookmark.contains("ReadBook.curTextChapter?.getPageByReadPos(ReadBook.durChapterPos)"))
        assertFalse(toggleBookmark.contains("readView.getCurVisiblePage()"))
        assertTrue(source.contains("private val bookmarkToggleMutex = Mutex()"))
        assertTrue(source.contains("bookmarkToggleMutex.withLock"))
    }

    /**
     * 书签确认前 pending：okButton 确认 / onDismiss 取消两分支都要复位 bookmarkTogglePending。
     *
     * 源码文本守卫降级理由：标志位复位挂在协程 lifecycleScope、bookmarkToggleMutex.withLock
     * 与对话框回调（okButton / onDismiss）上，属生命周期 / 并发接线，纯 JVM 不可构造状态机；
     * 下列 contains 仅作编译期存在性兜底，不验分支真实执行；加锁顺序与分支由代码审查 + 真机复核。
     */
    @Test
    fun `bookmark toggle remains pending until confirmation finishes`() {
        // —— 降级兜底：pending 状态 / 对话框回调接线（源码文本守卫，不验行为）——
        val source = bookmarkSource()
        val toggleBookmark = source.substringAfter("fun toggleBookmark()")
            .substringBefore("private suspend fun deleteBookmarks")
        assertTrue(toggleBookmark.contains("if (bookmarkTogglePending) return"))
        assertTrue(toggleBookmark.contains("onDismiss"))
        assertTrue(toggleBookmark.substringAfter("okButton {")
            .substringBefore("noButton()")
            .contains("bookmarkTogglePending = false"))
        assertTrue(toggleBookmark.substringAfter("onDismiss {")
            .contains("bookmarkTogglePending = false"))
    }

    @Test
    fun `bookmark indicator refresh waits for page content update`() {
        val source = source("app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt")
        val pageChanged = source.substringAfter("override fun pageChanged()")
            .substringBefore("private fun updateScrollReadPosition")
        assertFalse(pageChanged.substringBefore("handler.post {")
            .contains("upBookmarkIndicator()"))
        assertTrue(pageChanged.substringAfter("handler.post {")
            .substringBefore("}")
            .contains("upBookmarkIndicator()"))
    }

    /**
     * 书签指示器随动画页在两种头部模式下刷新。
     *
     * 源码文本守卫降级理由（渲染 / 布局 / 图标 / delegate 截图，A9 清单 R7 + R8）：
     *  - 指示器显隐、头部 / 正文模式尺寸、图标、无障碍标记、translation 定位绑在
     *    PageView 的 View 绑定与 doOnLayout 回调上；XML 节点尺寸 / contentDescription /
     *    src / 约束与 vector drawable pathData 属资源对账面；三个 PageDelegate 的
     *    curPage.screenshot(recorder/bitmap, canvas) 绑在 View 画布与动画目录上。
     *  - 以上均无纯 JVM 可测缝，下列 contains 仅作编译期存在性兜底，不验渲染结果、
     *    可达性与截图回调是否真的被调；像素 / 尺寸 / 图标 / 无障碍与截图接线归
     *    仪器化 / 真机 / 资源静态对账。
     */
    @Test
    fun `bookmark indicator follows the animated page in both header modes`() {
        // —— 降级兜底：View 渲染 / 资源 / delegate 接线（源码文本守卫，不验行为）——
        val controller = source("app/src/main/java/io/legado/app/ui/book/read/BookmarkController.kt")
        val update = controller.substringAfter("fun upBookmarkIndicator()")
        assertTrue(update.contains("pageView.showBookmarkIndicator(showIndicator)"))
        assertFalse(update.contains("readView.bookmarkIndicator"))

        val pageView = source("app/src/main/java/io/legado/app/ui/book/read/page/PageView.kt")
        val render = pageView.substringAfter("private fun renderReaderInfo()")
            .substringBefore("private data class ReaderInfoView")
        assertTrue(render.contains("view === binding.tvHeaderRight"))
        assertTrue(render.contains("bookmarkIndicatorVisible"))
        assertTrue(render.contains("view.minimumWidth = 32.dpToPx()"))
        assertTrue(render.contains("view.setTextIfNotEqual(\" \")"))
        assertTrue(render.contains("view.contentDescription = context.getString(R.string.bookmark)"))
        val showInHeader = pageView.substringAfter("fun showBookmarkIndicator(show: Boolean)")
            .substringBefore("private data class ReaderInfoView")
        assertTrue(showInHeader.contains("pageBookmarkIndicator.isVisible = show"))
        assertTrue(showInHeader.contains("if (showInHeader) 32 else 20"))
        assertTrue(showInHeader.contains("if (showInHeader) 32 else 40"))
        assertTrue(showInHeader.contains("R.drawable.ic_bookmark_long"))
        assertTrue(showInHeader.contains("View.IMPORTANT_FOR_ACCESSIBILITY_AUTO"))
        assertTrue(showInHeader.contains("doOnLayout"))
        assertTrue(showInHeader.contains("translationX"))
        assertTrue(showInHeader.contains("translationY"))
        assertTrue(showInHeader.contains("bookmarkIndicatorMarginRight("))
        assertTrue(showInHeader.contains("bookmarkIndicatorTop("))
        assertTrue(showInHeader.contains("binding.vwRoot.paddingRight"))
        assertTrue(showInHeader.contains("translationY = (headerHeight - top).toFloat()"))
        val insets = pageView.substringAfter("fun upPaddingDisplayCutouts()")
            .substringBefore("private fun upTipStyle()")
        assertTrue(insets.contains("readBookActivity?.upBookmarkIndicator()"))

        val activity = source("app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt")
        val styleRefresh = activity.substringAfter("2 -> {")
            .substringBefore("3 ->")
        assertTrue(styleRefresh.contains("readView.upStyle()"))
        assertTrue(styleRefresh.contains("upBookmarkIndicator()"))
        assertTrue(styleRefresh.indexOf("readView.upStyle()") <
                styleRefresh.indexOf("upBookmarkIndicator()"))

        val pageLayout = source("app/src/main/res/layout/view_book_page.xml")
        val pageOverlayId = "android:id=\"@+id/page_bookmark_indicator\""
        assertTrue(pageLayout.contains(pageOverlayId))
        val pageOverlay = pageLayout.substringAfter(pageOverlayId)
            .substringBefore("/>")
        assertFalse(pageLayout.contains("android:id=\"@+id/bookmark_indicator\""))
        assertTrue(pageOverlay.contains("android:layout_width=\"32dp\""))
        assertTrue(pageOverlay.contains("android:layout_height=\"32dp\""))
        assertTrue(pageOverlay.contains("android:contentDescription=\"@string/bookmark\""))
        assertTrue(pageOverlay.contains("android:importantForAccessibility=\"no\""))
        assertTrue(pageOverlay.contains("android:src=\"@drawable/ic_bookmark_filled\""))
        assertTrue(pageOverlay.contains("app:layout_constraintTop_toTopOf=\"parent\""))
        assertTrue(pageOverlay.contains("app:layout_constraintRight_toRightOf=\"parent\""))

        // 旧 activity_book_read.xml 已随 Compose 壳删除；书签指示器节点在 view_book_page.xml
        // （上方 pageOverlay 断言），活动层不再挂 bookmark_indicator 视图。
        assertFalse(activity.contains("override fun setPullBookmarkPageOffset"))

        val longIndicator = source("app/src/main/res/drawable/ic_bookmark_long.xml")
        assertTrue(longIndicator.contains("android:width=\"20dp\""))
        assertTrue(longIndicator.contains("android:height=\"40dp\""))
        // 旧图标路径基线（a9cae579d / 下线前原文一致）：竖向丝带底部带折角，
        // 完整 pathData = M4,0h12v40l-6,-5l-6,5z。
        assertTrue(longIndicator.contains("android:pathData=\"M4,0h12v40l-6,-5l-6,5z\""))

        val horizontal = source(
            "app/src/main/java/io/legado/app/ui/book/read/page/delegate/HorizontalPageDelegate.kt"
        )
        val cover = source(
            "app/src/main/java/io/legado/app/ui/book/read/page/delegate/CoverPageDelegate.kt"
        )
        val simulation = source(
            "app/src/main/java/io/legado/app/ui/book/read/page/delegate/SimulationPageDelegate.kt"
        )
        assertTrue(horizontal.contains("curPage.screenshot(curRecorder)"))
        assertTrue(cover.contains("curPage.screenshot(curRecorder)"))
        assertTrue(simulation.contains("curPage.screenshot(curBitmap, canvas)"))
        assertTrue(controller.substringAfter("fun resetBookmarkObserver()")
            .substringBefore("fun upBookmarkIndicator()")
            .contains("curPage.showBookmarkIndicator(false)"))
    }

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

        val activity = selectionSource()
        val handleTouch = activity.substringAfter("internal fun onTouch(v: View, event: MotionEvent)")
            .substringBefore("internal fun upSelectedStart")
        assertTrue(handleTouch.contains("readView.selectStartMoveAtRaw("))
        assertTrue(handleTouch.contains("readView.selectEndMoveAtRaw("))
        val finishHandleDrag = handleTouch.substringAfter(
            "MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->"
        )
        assertTrue(finishHandleDrag.contains("readView.dismissTextMagnifier()"))
        assertTrue(finishHandleDrag.contains("readView.curPage.resetReverseCursor()"))
        assertTrue(finishHandleDrag.contains("showTextActionMenu()"))
    }

    private fun source(relativePath: String): String {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        val root = generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
        return File(root, relativePath).readText()
    }

    /**
     * 书签子系统已拆到 BookmarkController.kt：toggleBookmark / 字段只在该件断言，
     * 直读控制器单件，避免 Activity 委托行先命中把切段撑过整份 Activity 源码。
     */
    private fun bookmarkSource(): String =
        source("app/src/main/java/io/legado/app/ui/book/read/BookmarkController.kt")

    /**
     * 选区/光标手势已拆到 SelectionController.kt：onTouch 段直读控制器单件，
     * 避免 Activity 委托行先命中把切段撑过整份 Activity 源码。
     */
    private fun selectionSource(): String =
        source("app/src/main/java/io/legado/app/ui/book/read/SelectionController.kt")
}
