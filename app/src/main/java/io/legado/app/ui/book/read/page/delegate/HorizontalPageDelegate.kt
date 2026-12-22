package io.legado.app.ui.book.read.page.delegate

import android.view.MotionEvent
import android.view.VelocityTracker
import io.legado.app.ui.book.read.ink.ReaderLayoutPolicy
import io.legado.app.ui.book.read.page.ReadView
import io.legado.app.ui.book.read.page.entities.PageDirection
import io.legado.app.utils.canvasrecorder.CanvasRecorderFactory
import io.legado.app.utils.screenshot

/** A-2：速度追踪器计算单位（px/s），与阈值 [ReaderLayoutPolicy.FLING_VELOCITY_PX_S] 同口径。 */
private const val VELOCITY_UNIT_PX_S: Int = 1000

abstract class HorizontalPageDelegate(readView: ReadView) : PageDelegate(readView) {

    protected var curRecorder = CanvasRecorderFactory.create()
    protected var prevRecorder = CanvasRecorderFactory.create()
    protected var nextRecorder = CanvasRecorderFactory.create()
    private val slopSquare get() = readView.pageSlopSquare2

    // A-2：松手速度追踪器；DOWN 重置、移动累计、抬起算速度，供子类按「位移或速度」双口径判定翻页。
    private val velocityTracker: VelocityTracker = VelocityTracker.obtain()
    private var lastFlingVelocityX: Float = 0f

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
                velocityTracker.clear()
                velocityTracker.addMovement(event)
            }

            MotionEvent.ACTION_MOVE -> {
                velocityTracker.addMovement(event)
                onScroll(event)
            }

            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_UP -> {
                velocityTracker.addMovement(event)
                velocityTracker.computeCurrentVelocity(VELOCITY_UNIT_PX_S)
                lastFlingVelocityX = velocityTracker.xVelocity
                onAnimStart(readView.defaultAnimationSpeed)
            }
        }
    }

    /** A-2：最近一次抬起的水平速度（px/s）；子类松手判定据此补速度维度。 */
    protected fun flingVelocityX(): Float = lastFlingVelocityX

    /** A-2：速度是否过甩动阈值（方向与当前翻页方向一致才计为有效翻页甩动）。 */
    protected fun isFlingTurn(): Boolean {
        val vx = lastFlingVelocityX
        if (kotlin.math.abs(vx) < ReaderLayoutPolicy.FLING_VELOCITY_PX_S) return false
        return when (mDirection) {
            PageDirection.NEXT -> vx < 0f
            PageDirection.PREV -> vx > 0f
            else -> false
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
        velocityTracker.recycle()
    }

}
