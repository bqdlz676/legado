package io.legado.app.ui.book.read.ink.scroll

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import androidx.compose.ui.graphics.toArgb
import io.legado.app.core.compute.ContentBounds
import io.legado.app.core.compute.PinchGesture
import io.legado.app.core.compute.ScrollZoomContract
import io.legado.app.core.compute.ZoomAnchor
import io.legado.app.core.compute.ZoomContext
import io.legado.app.core.compute.ZoomPhase
import io.legado.app.core.compute.ZoomResult
import io.legado.app.ui.book.read.ink.D20Palette
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.components.ComponentTokens
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sqrt

/**
 * 卷轴模式正文自绘 View（切片-09 §3.4）。
 *
 * 职责：正文排成横向长卷，单指横划 = 画卷滚动展开；左右两缘为木质卷轴杆；双指捏合缩放决策
 * 走 core [ScrollZoomContract]（进行中预览 / 松手就近分档吸附 / 上下限钳制），版心与杆位几何
 * 走 [ScrollRollGeometry]（内核 [ScrollMountLayout]），本 View 只做绘制与触摸，不另算几何。
 *
 * 〔色值口径〕纸面 / 墨色 / 金 / 次阶 / 表面色由外壳色板 [D20Palette] 灌入；木杆基色取
 * [ComponentTokens.brandCopper]，木纹丝取 [ComponentTokens.brandGoldDeep]；本件不写裸 hex，
 * 不用渐变 Brush（木纹为等距竖丝，不画线性渐变）。
 *
 * 〔边界兜底〕空章 / 内核拒装时画明确空态文案，不出空白页；偏移与倍率恒夹在 [0, maxOffset] /
 * [ZOOM_MIN, ZOOM_MAX] 区间，不允许甩出卷外。
 */
class ScrollRollView(context: Context) : View(context) {

    // ── 绑定数据（由外壳 Composable 灌入） ──

    private var bodyText: String = ""
    private var title: String? = null
    private var bodySizePx: Float = 18f

    private var paperArgb: Int = ComponentTokens.bgPage.toArgb()
    private var inkArgb: Int = ComponentTokens.textPrimary.toArgb()
    private var goldArgb: Int = ComponentTokens.brandGold.toArgb()
    private var mutedArgb: Int = ComponentTokens.textTertiary.toArgb()
    private var surfaceArgb: Int = ComponentTokens.bgSurface.toArgb()

    // ── 滚动 / 缩放状态 ──

    private var layout: ScrollRollGeometry.RollLayout? = null
    private var offsetPx: Float = 0f
    private var maxOffset: Float = 0f
    private var scale: Float = 1f

    private var lastX: Float = 0f
    private var lastMoveTime: Long = 0L
    private var lastVelocity: Float = 0f
    private var gestureActive: Boolean = false
    private var gestureBaseScale: Float = 1f

    // ── 画笔 ──

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = InkFonts.viewTypeface
    }
    private val textPaintBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = InkFonts.viewTypefaceBold
    }
    private val woodPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ComponentTokens.brandCopper.toArgb()
        style = Paint.Style.FILL
    }
    private val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ComponentTokens.brandGoldDeep.toArgb()
        style = Paint.Style.STROKE
        strokeWidth = 1f
    }
    private val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ComponentTokens.brandGold.toArgb()
        style = Paint.Style.FILL
    }
    private val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = surfaceArgb
        style = Paint.Style.FILL
    }
    private val paperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = paperArgb
        style = Paint.Style.FILL
    }

    /** 捏合缩放检测器：进行中交内核 zoom()，松手交内核 settle() 就近吸附字号档。 */
    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
            gestureActive = true
            gestureBaseScale = scale
            return true
        }

        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val gesture = PinchGesture(
                spanRatio = detector.scaleFactor,
                anchor = ZoomAnchor(
                    x = detector.focusX,
                    y = detector.focusY,
                    content = ContentBounds(width.toFloat(), height.toFloat()),
                ),
            )
            when (val result = ScrollZoomContract.zoom(gesture, zoomContext(gestureBaseScale))) {
                is ZoomResult.Zoomed -> scale = result.scale
                is ZoomResult.Clamped -> scale = result.scale
                is ZoomResult.Snapped, is ZoomResult.InsufficientData -> Unit
            }
            invalidate()
            return true
        }

        override fun onScaleEnd(detector: ScaleGestureDetector) {
            gestureActive = false
            val settled = ScrollZoomContract.settle(scale, zoomContext(gestureBaseScale).copy(phase = ZoomPhase.SETTLED))
            when (settled) {
                is ZoomResult.Snapped -> scale = settled.scale
                is ZoomResult.Clamped -> scale = settled.scale
                is ZoomResult.Zoomed, is ZoomResult.InsufficientData -> Unit
            }
            relayout()
            invalidate()
        }
    })

    /** 松手回弹弹簧：二阶质量-弹簧-阻尼，刚度 / 阻尼比复用翻页弹簧档（InkTokens）。 */
    private val reboundSpring = PositionSpring(
        InkTokens.PEEL_SPRING_STIFFNESS,
        InkTokens.PEEL_SPRING_DAMPING_RATIO,
    )
    private var lastFrameMs: Long = 0L
    private val springRunnable = Runnable { stepSpring() }

    // ── 外壳接入 ──

    /**
     * 灌入章节文本与色板。文本复用既有章节扩展口径（标题 + 正文），不另存第二份章内真值。
     */
    fun bind(bodyText: String, title: String?, bodySizePx: Float, palette: D20Palette) {
        this.bodyText = bodyText
        this.title = title
        this.bodySizePx = bodySizePx.coerceAtLeast(1f)
        paperArgb = palette.paper.toArgb()
        inkArgb = palette.ink.toArgb()
        goldArgb = palette.gold.toArgb()
        mutedArgb = palette.muted.toArgb()
        surfaceArgb = palette.surface.toArgb()
        paperPaint.color = paperArgb
        bandPaint.color = surfaceArgb
        capPaint.color = goldArgb
        relayout()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) {
        relayout()
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        if (gestureActive) return true

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                removeCallbacks(springRunnable)
                lastX = event.x
                lastMoveTime = event.eventTime
                lastVelocity = 0f
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastX
                val dt = (event.eventTime - lastMoveTime).coerceAtLeast(1L)
                lastVelocity = -dx / dt * 1000f
                lastX = event.x
                lastMoveTime = event.eventTime
                offsetPx = (offsetPx - dx).coerceIn(0f, maxOffset)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                startRebound()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    // ── 绘制 ──

    override fun onDraw(canvas: Canvas) {
        val layout = layout ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        val cellPx = bodySizePx * scale

        // 纸面整幅打底。
        canvas.drawRect(0f, 0f, w, h, paperPaint)

        // 包首 / 拖尾带（表面色派生，不画渐变）。
        canvas.drawRect(
            layout.tail.xCells * cellPx, 0f,
            (layout.tail.xCells + layout.tail.widthCells) * cellPx, h,
            bandPaint,
        )
        canvas.drawRect(
            layout.wrapper.xCells * cellPx, 0f,
            (layout.wrapper.xCells + layout.wrapper.widthCells) * cellPx, h,
            bandPaint,
        )

        drawRods(canvas, layout, cellPx, h)
        drawColumns(canvas, layout, cellPx)

        if (combinedChars().isEmpty()) {
            drawEmptyHint(canvas, w, h)
        }
    }

    /** 两侧木质卷轴杆：圆角木杆 + 等距竖丝木纹 + 上下金杆头；色全取 token，无渐变。 */
    private fun drawRods(canvas: Canvas, layout: ScrollRollGeometry.RollLayout, cellPx: Float, h: Float) {
        for (rod in layout.rods) {
            val rodW = rod.diameterCells * cellPx
            val left = rod.anchorX * cellPx - rodW / 2f
            val capH = rodW * 0.55f
            canvas.drawRoundRect(RectF(left, 0f, left + rodW, h), rodW * 0.3f, rodW * 0.3f, woodPaint)
            // 木纹竖丝：三等距竖线，深金丝压在铜木底上。
            for (f in 1..2) {
                val sx = left + rodW * f / 3f
                canvas.drawLine(sx, rodW * 0.4f, sx, h - rodW * 0.4f, streakPaint)
            }
            // 上下杆头（金）。
            canvas.drawRoundRect(RectF(left, 0f, left + rodW, capH), rodW * 0.2f, rodW * 0.2f, capPaint)
            canvas.drawRoundRect(
                RectF(left, h - capH, left + rodW, h),
                rodW * 0.2f, rodW * 0.2f, capPaint,
            )
        }
    }

    /** 正文列：自右向左竖排，可见列外不画；标题列加粗。 */
    private fun drawColumns(canvas: Canvas, layout: ScrollRollGeometry.RollLayout, cellPx: Float) {
        val chars = combinedChars()
        if (chars.isEmpty()) return

        val bodyLeft = layout.body.xCells * cellPx
        val bodyTop = layout.body.yCells * cellPx
        val bodyW = layout.body.widthCells * cellPx
        val bodyRight = bodyLeft + bodyW
        val lineHeightPx = layout.lineHeightCells * cellPx
        val pitchPx = (ScrollRollGeometry.COLUMN_WIDTH_CELLS + ScrollRollGeometry.COLUMN_GAP_CELLS) * cellPx
        val fontSizePx = bodySizePx * scale

        val cMin = floor(offsetPx / pitchPx).toInt() - 1
        val cMax = ceil((offsetPx + bodyW) / pitchPx).toInt() + 1
        val titleLen = title?.length ?: 0

        textPaint.textSize = fontSizePx
        textPaintBold.textSize = fontSizePx

        for (c in cMin..cMax) {
            if (c < 0 || c >= layout.columns) continue
            val rightEdge = bodyRight - c * pitchPx - offsetPx
            val colLeft = rightEdge - ScrollRollGeometry.COLUMN_WIDTH_CELLS * cellPx
            for (r in 0 until layout.linesPerColumn) {
                val idx = c * layout.linesPerColumn + r
                if (idx >= chars.length) break
                val ch = chars[idx].toString()
                val cx = colLeft + cellPx / 2f
                val baseline = bodyTop + r * lineHeightPx + (lineHeightPx - fontSizePx) / 2f + fontSizePx * 0.82f
                val paint = if (idx < titleLen) textPaintBold else textPaint
                paint.color = inkArgb
                canvas.drawText(ch, cx, baseline, paint)
            }
        }
    }

    private fun drawEmptyHint(canvas: Canvas, w: Float, h: Float) {
        textPaint.textSize = bodySizePx * scale
        textPaint.color = mutedArgb
        canvas.drawText("本章暂无正文", w / 2f, h / 2f, textPaint)
    }

    // ── 内部实现 ──

    private fun combinedChars(): String {
        val t = title.orEmpty()
        return t + bodyText
    }

    private fun relayout() {
        if (width <= 0 || height <= 0) return
        val cellPx = bodySizePx * scale
        layout = ScrollRollGeometry.plan(
            axisWidthCells = width / cellPx,
            axisHeightCells = height / cellPx,
            bodyChars = combinedChars().length,
        )
        val contentW = layout!!.contentLengthCells * cellPx
        val bodyW = layout!!.body.widthCells * cellPx
        maxOffset = max(0f, contentW - bodyW)
        offsetPx = offsetPx.coerceIn(0f, maxOffset)
    }

    private fun zoomContext(baseScale: Float): ZoomContext = ZoomContext(
        baseScale = baseScale,
        minScale = ZOOM_MIN_SCALE,
        maxScale = ZOOM_MAX_SCALE,
        baseFontSizePx = bodySizePx,
        tiers = listOf(bodySizePx * 0.85f, bodySizePx, bodySizePx * 1.15f),
        phase = ZoomPhase.ACTIVE,
        currentOffset = null,
    )

    private fun startRebound() {
        val target = if (offsetPx > maxOffset / 2f) maxOffset else 0f
        reboundSpring.target = target
        reboundSpring.snapTo(offsetPx)
        reboundSpring.velocity = lastVelocity
        lastFrameMs = System.currentTimeMillis()
        postOnAnimation(springRunnable)
    }

    private fun stepSpring() {
        val now = System.currentTimeMillis()
        val dt = ((now - lastFrameMs) / 1000f).coerceIn(0.001f, 0.05f)
        lastFrameMs = now
        reboundSpring.update(dt)
        offsetPx = reboundSpring.value.coerceIn(0f, maxOffset)
        invalidate()
        if (!reboundSpring.settled) {
            postOnAnimation(springRunnable)
        } else {
            removeCallbacks(springRunnable)
        }
    }

    /**
     * 位置弹簧（二阶质量-弹簧-阻尼，目标任意）：与 [PeelSpring] 同套积分口径，
     * 区别是目标为卷偏移 px 而非掀角进度 0..1。纯 Kotlin 积分，不依赖动画框架类。
     */
    private class PositionSpring(
        val stiffness: Float,
        val dampingRatio: Float,
    ) {
        var value: Float = 0f
            private set
        var velocity: Float = 0f
            set(value) {
                field = value.coerceIn(-MAX_VELOCITY, MAX_VELOCITY)
            }
        var target: Float = 0f

        fun snapTo(v: Float) {
            value = v
            velocity = 0f
        }

        fun update(dtSeconds: Float): Float {
            if (dtSeconds <= 0f || dtSeconds.isInfinite() || dtSeconds.isNaN()) return value
            val omega = sqrt(stiffness)
            val force = -stiffness * (value - target) - 2f * dampingRatio * omega * velocity
            velocity += force * dtSeconds
            value += velocity * dtSeconds
            if (value.isNaN() || value.isInfinite()) snapTo(target)
            return value
        }

        val settled: Boolean
            get() = kotlin.math.abs(value - target) < SETTLE_VALUE_EPSILON &&
                kotlin.math.abs(velocity) < SETTLE_VELOCITY_EPSILON

        private companion object {
            const val SETTLE_VALUE_EPSILON = 0.5f
            const val SETTLE_VELOCITY_EPSILON = 20f
            const val MAX_VELOCITY = 4000f
        }
    }

    private companion object {
        /** 缩放倍率下限（相对基准字号）。 */
        const val ZOOM_MIN_SCALE = 0.85f

        /** 缩放倍率上限（相对基准字号）。 */
        const val ZOOM_MAX_SCALE = 1.15f
    }
}
