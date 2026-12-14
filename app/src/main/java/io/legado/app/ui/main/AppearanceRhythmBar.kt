package io.legado.app.ui.main

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import io.legado.app.ui2.skin.spec.SkinRegistry

/**
 * 人物「出场节奏」密度条：把出场记录按章节归一位置分桶，横向画一组暖金柱，一眼看出人物在全书哪一段活跃。
 *
 * 为什么分桶：全书章节可能上百，逐章画柱会碎成细缝且看不清趋势；压成固定桶数后，柱高与亮度表达该段密度。
 * 本 View 只做观感自绘 + 桶命中分发：不读表、不算口径、不做排序；分桶数据与可点标记由调用方算好后 [setData] 传入。
 * 无数据时整条不绘制；是否占高度（整块省略）由调用方决定，本 View 不自行 GONE。
 *
 * Q-810：支持按桶点击跳章。View 不持有出场记录、不判 bookId/order 有效性；哪些桶可点由调用方按
 * [setData] 的 clickableBuckets 对齐传入，回调只回桶下标，跳转 Intent 通道由调用方复用既有详情页写法。
 */
class AppearanceRhythmBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    /** 默认桶数 24：跨度大的书压成 24 格，密度足够看出活跃段又不至于碎成细缝；跨度小由调用方给更小桶数。 */
    private var buckets: IntArray = IntArray(0)
    private var total: Int = 0
    // 与 buckets 逐桶对齐：true 表示该桶有可回书的代表性记录，触摸命中后才派发点击；false 桶不响应点击。
    private var clickableBuckets: BooleanArray = BooleanArray(0)
    // 桶点击回调：参数为桶下标；null 时整条不可点，不挂触摸响应、不置 clickable。
    private var onBucketClick: ((Int) -> Unit)? = null

    private val d = resources.displayMetrics.density

    // 底槽：低透明暖灰圆角条，压住墨底但不抢暖金柱的视觉权重。
    // 普通 View 取不到 CompositionLocal，回落默认皮肤色板 [SkinRegistry.default]；槽位 strokeHairline（半透墨），不复制色值常量。
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color(SkinRegistry.default.palette.strokeHairline).toArgb()
    }

    // 柱色两端由色板槽算出：底沉取 gold3（铜金）、顶亮由 gold1（暖金）向白提亮，避免内联 hex。
    private val barBottom = Color(SkinRegistry.default.palette.gold3).toArgb()
    private val barTop = ColorUtils.blendARGB(Color(SkinRegistry.default.palette.gold1).toArgb(), android.graphics.Color.WHITE, 0.3f)
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /**
     * 入桶计数 + 总出场次数 + 可点桶标记；传入后触发重绘。
     * 为什么 total 单独传：空桶数组与全零桶（异常数据）都要能早退，不靠数组成员和推断。
     * 为什么 clickableBuckets 由调用方给：是否可跳取决于记录的 bookId 是否有效、order 是否可用，属出场表口径，View 不持有该知识。
     */
    fun setData(buckets: IntArray, total: Int, clickableBuckets: BooleanArray = BooleanArray(0)) {
        this.buckets = buckets
        this.total = total
        this.clickableBuckets = clickableBuckets
        invalidate()
    }

    /**
     * 注册桶点击回调；传 null 解除。回调只回桶下标，bookId/order 由调用方按自己持有的代表性记录取。
     * 为什么有回调才置 clickable：无障碍 TalkBack 与触摸链路按可点态播报；无回调时不响应点击，避免假装能点（与摘要行/最近出场同一观感口径）。
     */
    fun setOnBucketClickListener(listener: ((Int) -> Unit)?) {
        onBucketClick = listener
        isClickable = listener != null
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val n = buckets.size
            val w = width.toFloat()
            // 零桶 / 尚未布局：无桶可命中，交回父级默认处理，不越界取宽。
            if (n == 0 || w <= 0f) return super.onTouchEvent(event)
            // 命中判定按桶宽取整：x 除以单桶宽后取整归桶；边界桶下标夹紧到 0..n-1，防止贴边误判到不存在的桶。
            val barW = w / n
            var idx = (event.x / barW).toInt()
            idx = idx.coerceIn(0, n - 1)
            val listener = onBucketClick ?: return super.onTouchEvent(event)
            val clickable = idx < clickableBuckets.size && clickableBuckets[idx]
            if (!clickable) return false
            // 必须走 performClick() 分发：无障碍规范要求点击动作由 performClick 触发，不直接调监听方法。
            performClick()
            listener.invoke(idx)
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        // 零记录早退：无桶或总次数 ≤0 时整条不画，避免空底槽占一条观感占位。
        if (buckets.isEmpty() || total <= 0) return

        val radius = 6f * d // 圆角半径上限 6dp，与详情页墨底卡片圆角口径一致；dp 换算不硬编码 px。
        // 底槽：整条通栏圆角槽，柱体在槽内自下而上升起。
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, trackPaint)

        val n = buckets.size
        val gap = 1.5f * d
        val barW = (w - gap * (n - 1)) / n
        if (barW <= 0f) return
        val max = buckets.maxOrNull() ?: 0
        if (max <= 0) return

        val topPad = 4f * d
        val bottomPad = 4f * d
        val usableH = h - topPad - bottomPad
        // 稀疏柱也保留一截最低高度，避免单章登场的人物只剩一个点看不见。
        val minBarH = usableH * 0.3f

        for (i in 0 until n) {
            val count = buckets[i]
            if (count <= 0) continue
            val density = count.toFloat() / max
            val barH = minBarH + usableH * 0.7f * density
            val left = i * (barW + gap)
            val right = left + barW
            val top = h - bottomPad - barH
            // 暖金渐变：顶亮（令牌提亮）→ 底沉（铜金），纵向贴合柱体升起方向；密度越高 alpha 越亮。
            barPaint.shader = LinearGradient(
                0f, top, 0f, h - bottomPad,
                barTop, barBottom,
                android.graphics.Shader.TileMode.CLAMP
            )
            barPaint.alpha = (120 + 135 * density).toInt().coerceIn(120, 255)
            canvas.drawRoundRect(left, top, right, h - bottomPad, radius, radius, barPaint)
        }
    }
}
