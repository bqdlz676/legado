package io.legado.app.ui.book.read.page.delegate

import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.animation.DecelerateInterpolator
import android.widget.Scroller
import androidx.annotation.CallSuper
import com.google.android.material.snackbar.Snackbar
import io.legado.app.R
import io.legado.app.ui.book.read.page.PageView
import io.legado.app.ui.book.read.page.ReadView
import io.legado.app.ui.book.read.page.entities.PageDirection
import io.legado.app.ui.components.ComponentPalette
import kotlin.math.abs

/** A-17：按键 / 外设翻页统一节流窗（ms）；转发组件库单源 [ComponentPalette.PAGE_TURN_THROTTLE_MS]，与滚轮防抖同节奏。 */
private val keyTurnThrottleMs: Long = ComponentPalette.PAGE_TURN_THROTTLE_MS.toLong()

abstract class PageDelegate(protected val readView: ReadView) {

    protected val context: Context = readView.context

    //起始点
    protected val startX: Float get() = readView.startX
    protected val startY: Float get() = readView.startY

    //上一个触碰点
    protected val lastX: Float get() = readView.lastX
    protected val lastY: Float get() = readView.lastY

    //触碰点
    protected val touchX: Float get() = readView.touchX
    protected val touchY: Float get() = readView.touchY

    protected val nextPage: PageView get() = readView.nextPage
    val curPage: PageView get() = readView.curPage
    protected val prevPage: PageView get() = readView.prevPage

    protected var viewWidth: Int = readView.width
    protected var viewHeight: Int = readView.height

    // A-1：减速插值（Decelerate 1.2f）替代线性匀速——翻页到位段收减速收敛，消除机械匀速手感；
    // 曲率与组件库 pageTurnEasing 同向，不另立第二套缓动口径。
    protected val scroller: Scroller by lazy {
        Scroller(readView.context, DecelerateInterpolator(1.2f))
    }

    /** A-17：最近一次按键翻页时间戳（uptime ms），与 [keyTurnPage] 节流闸门配对。 */
    private var lastKeyTurnMs: Long = 0L

    private val snackBar: Snackbar by lazy {
        Snackbar.make(readView, "", Snackbar.LENGTH_SHORT)
    }

    var isMoved = false
    var noNext = true

    //移动方向
    var mDirection = PageDirection.NONE
    var isCancel = false
    var isRunning = false
    var isStarted = false

    // 已删未用旧选区标记 selectedOnDown：选区按下态已由 ReadView 自持字段承载，本基类字段零读写。

    init {
        curPage.resetPageOffset()
    }

    open fun fling(
        startX: Int, startY: Int, velocityX: Int, velocityY: Int,
        minX: Int, maxX: Int, minY: Int, maxY: Int
    ) {
        scroller.fling(startX, startY, velocityX, velocityY, minX, maxX, minY, maxY)
        isRunning = true
        isStarted = true
        readView.invalidate()
    }

    protected fun startScroll(startX: Int, startY: Int, dx: Int, dy: Int, animationSpeed: Int) {
        val duration = if (dx != 0) {
            (animationSpeed * abs(dx)) / viewWidth
        } else {
            (animationSpeed * abs(dy)) / viewHeight
        }
        scroller.startScroll(startX, startY, dx, dy, duration)
        isRunning = true
        isStarted = true
        readView.invalidate()
    }

    protected fun stopScroll() {
        isStarted = false
        readView.post {
            isMoved = false
            isRunning = false
            readView.invalidate()
        }
    }

    @CallSuper
    open fun setViewSize(width: Int, height: Int) {
        viewWidth = width
        viewHeight = height
    }

    open fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            readView.setTouchPoint(scroller.currX.toFloat(), scroller.currY.toFloat())
        } else if (isStarted) {
            onAnimStop()
            stopScroll()
        }
    }

    open fun onScroll() = Unit

    abstract fun abortAnim()

    abstract fun onAnimStart(animationSpeed: Int) //scroller start

    abstract fun onDraw(canvas: Canvas) //绘制

    abstract fun onAnimStop() //scroller finish

    abstract fun nextPageByAnim(animationSpeed: Int)

    abstract fun prevPageByAnim(animationSpeed: Int)

    open fun keyTurnPage(direction: PageDirection) {
        // A-17：动画 / fling 整定期间按键一律拒绝（不排队、不缓存），各翻页委托共用基类此入口，
        // 拒绝策略全站一致；整定完成后由下方时间戳闸门放行下一次翻页。
        if (isRunning) return
        // A-17：动画整定外再叠一层时间戳节流，音量键连点 / 长按重复与滚轮共用同一节奏，
        // 避免 fling 未整定完成时叠翻多页；长按重复同样受本档限速（250ms 一档，快翻不迟钝、连发不连翻）。
        val now = SystemClock.uptimeMillis()
        if (now - lastKeyTurnMs < keyTurnThrottleMs) return
        lastKeyTurnMs = now
        when (direction) {
            PageDirection.NEXT -> nextPageByAnim(100)
            PageDirection.PREV -> prevPageByAnim(100)
            else -> return
        }
    }

    @CallSuper
    open fun setDirection(direction: PageDirection) {
        mDirection = direction
    }

    /**
     * 触摸事件处理
     */
    abstract fun onTouch(event: MotionEvent)

    /**
     * 按下
     */
    fun onDown() {
        //是否移动
        isMoved = false
        //是否存在下一章
        noNext = false
        //是否正在执行动画
        isRunning = false
        //取消
        isCancel = false
        //是下一章还是前一章
        setDirection(PageDirection.NONE)
    }

    /**
     * 判断是否有上一页
     */
    fun hasPrev(): Boolean {
        if (readView.pageFactory.isRefreshingResources) return false
        val hasPrev = readView.pageFactory.hasPrev()
        if (!hasPrev) {
            if (!snackBar.isShown) {
                snackBar.setText(R.string.no_prev_page)
                snackBar.show()
            }
        }
        return hasPrev
    }

    /**
     * 判断是否有下一页
     */
    fun hasNext(): Boolean {
        if (readView.pageFactory.isRefreshingResources) return false
        val hasNext = readView.pageFactory.hasNext()
        if (!hasNext) {
            readView.callBack.autoPageStop()
            if (!snackBar.isShown) {
                snackBar.setText(R.string.no_next_page)
                snackBar.show()
            }
        }
        return hasNext
    }

    fun dismissSnackBar() {
        // 判断snackBar是否显示，并关闭
        if (snackBar.isShown) {
            snackBar.dismiss()
        }
    }

    fun postInvalidate() {
        if (isStarted && isRunning && this is HorizontalPageDelegate) {
            readView.post {
                if (isStarted && isRunning) {
                    setBitmap()
                    readView.invalidate()
                }
            }
        }
    }

    open fun onDestroy() {
        // run on destroy
    }

}
