package io.legado.app.ui.book.read.page.delegate

import android.view.MotionEvent
import io.legado.app.core.compute.HorizontalPaginationPlan
import io.legado.app.ui.book.read.page.ReadView
import io.legado.app.ui.book.read.page.entities.PageDirection
import io.legado.app.utils.canvasrecorder.CanvasRecorderFactory
import io.legado.app.utils.screenshot

abstract class HorizontalPageDelegate(readView: ReadView) : PageDelegate(readView) {

    protected var curRecorder = CanvasRecorderFactory.create()
    protected var prevRecorder = CanvasRecorderFactory.create()
    protected var nextRecorder = CanvasRecorderFactory.create()
    private val slopSquare get() = readView.pageSlopSquare2

    /**
     * 横排分页编排结果（方向决策 + 页表 + 主题 / 高亮快照）。
     *
     * 为什么挂在 delegate 上：翻页手势与动画由本族 delegate 承接，方向是否横排、页表由
     * [HorizontalPaginationPlan] 在 core 侧算好后回绑；非横排结果留在 [pagePlan]，翻页链路
     * 据此区分横排驱动与既有竖排 / 滚动分支。未绑定时按非横排保守处置。
     */
    internal var pagePlan: HorizontalPaginationPlan.PlanResult? = null
        private set

    /** 当前编排结果是否为可分页的横排；非横排、空章或未绑定时均为 false。 */
    val isHorizontalLayout: Boolean
        get() = pagePlan is HorizontalPaginationPlan.PlanResult.Horizontal

    /** 回绑 core 编排结果；壳层在翻页动画重建后调用，旧结果随即被替换，不留兼容缓存。 */
    fun bindPlan(result: HorizontalPaginationPlan.PlanResult) {
        pagePlan = result
    }

    override fun setDirection(direction: PageDirection) {
        super.setDirection(direction)
        setBitmap()
    }

    open fun setBitmap() {
        when (mDirection) {
            PageDirection.PREV -> {
                prevPage.screenshot(prevRecorder)
                curPage.screenshot(curRecorder)
            }

            PageDirection.NEXT -> {
                nextPage.screenshot(nextRecorder)
                curPage.screenshot(curRecorder)
            }

            else -> Unit
        }
    }

    fun upRecorder() {
        curRecorder.recycle()
        prevRecorder.recycle()
        nextRecorder.recycle()
        curRecorder = CanvasRecorderFactory.create()
        prevRecorder = CanvasRecorderFactory.create()
        nextRecorder = CanvasRecorderFactory.create()
    }

    override fun onTouch(event: MotionEvent) {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                abortAnim()
            }

            MotionEvent.ACTION_MOVE -> {
                onScroll(event)
            }

            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_UP -> {
                onAnimStart(readView.defaultAnimationSpeed)
            }
        }
    }

    private fun onScroll(event: MotionEvent) {
        val action: Int = event.action
        val pointerUp =
            action and MotionEvent.ACTION_MASK == MotionEvent.ACTION_POINTER_UP
        val skipIndex = if (pointerUp) event.actionIndex else -1
        // Determine focal point
        var sumX = 0f
        var sumY = 0f
        val count: Int = event.pointerCount
        for (i in 0 until count) {
            if (skipIndex == i) continue
            sumX += event.getX(i)
            sumY += event.getY(i)
        }
        val div = if (pointerUp) count - 1 else count
        val focusX = sumX / div
        val focusY = sumY / div
        //判断是否移动了
        if (!isMoved) {
            val deltaX = (focusX - startX).toInt()
            val deltaY = (focusY - startY).toInt()
            val distance = deltaX * deltaX + deltaY * deltaY
            isMoved = distance > slopSquare
            if (isMoved) {
                readView.markReadPositionChanged()
                if (focusX - startX > 0) {
                    //如果上一页不存在
                    if (!hasPrev()) {
                        noNext = true
                        return
                    }
                    setDirection(PageDirection.PREV)
                } else {
                    //如果不存在表示没有下一页了
                    if (!hasNext()) {
                        noNext = true
                        return
                    }
                    setDirection(PageDirection.NEXT)
                }
                readView.setStartPoint(focusX, focusY, false)
            }
        }
        if (isMoved) {
            // Allow switching direction while keeping finger down: if user reverses
            // across the start point we switch mDirection so the UI follows the finger.
            val delta = focusX - startX
            if (mDirection == PageDirection.NEXT && delta > 0) {
                if (!hasPrev()) {
                    noNext = true
                    return
                }
                setDirection(PageDirection.PREV)
                readView.setStartPoint(focusX, focusY, false)
            } else if (mDirection == PageDirection.PREV && delta < 0) {
                if (!hasNext()) {
                    noNext = true
                    return
                }
                setDirection(PageDirection.NEXT)
                readView.setStartPoint(focusX, focusY, false)
            }
            isCancel = if (mDirection == PageDirection.NEXT) focusX > lastX else focusX < lastX
            isRunning = true
            //设置触摸点
            readView.setTouchPoint(focusX, focusY)
        }
    }

    override fun abortAnim() {
        isStarted = false
        isMoved = false
        isRunning = false
        if (!scroller.isFinished) {
            readView.isAbortAnim = true
            scroller.abortAnimation()
            if (!isCancel) {
                readView.fillPage(mDirection)
                readView.invalidate()
            }
        } else {
            readView.isAbortAnim = false
        }
    }

    override fun nextPageByAnim(animationSpeed: Int) {
        abortAnim()
        if (!hasNext()) return
        setDirection(PageDirection.NEXT)
        val y = when {
            startY > viewHeight / 2 -> viewHeight.toFloat() * 0.9f
            else -> 1f
        }
        readView.setStartPoint(viewWidth.toFloat() * 0.9f, y, false)
        onAnimStart(animationSpeed)
    }

    override fun prevPageByAnim(animationSpeed: Int) {
        abortAnim()
        if (!hasPrev()) return
        setDirection(PageDirection.PREV)
        readView.setStartPoint(0f, viewHeight.toFloat(), false)
        onAnimStart(animationSpeed)
    }

    override fun onDestroy() {
        super.onDestroy()
        prevRecorder.recycle()
        curRecorder.recycle()
        nextRecorder.recycle()
    }

}
