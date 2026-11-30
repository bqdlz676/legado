package io.legado.app.ui.main

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

/**
 * 人物「出场节奏」密度条：把出场记录按章节归一位置分桶，横向画一组暖金柱，一眼看出人物在全书哪一段活跃。
 *
 * 为什么分桶：全书章节可能上百，逐章画柱会碎成细缝且看不清趋势；压成固定桶数后，柱高与亮度表达该段密度。
 * 本 View 只做观感自绘：不读表、不算口径、不做排序；分桶数据由调用方按既有出场查询口径算好后 [setData] 传入。
 * 无数据时整条不绘制；是否占高度（整块省略）由调用方决定，本 View 不自行 GONE。
 */
class AppearanceRhythmBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    /** 默认桶数 24：跨度大的书压成 24 格，密度足够看出活跃段又不至于碎成细缝；跨度小由调用方给更小桶数。 */
    private var buckets: IntArray = IntArray(0)
    private var total: Int = 0

    private val d = resources.displayMetrics.density

    // 底槽：低透明暖灰圆角条，压住墨底但不抢暖金柱的视觉权重。
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x337A6E58
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /**
     * 入桶计数 + 总出场次数；传入后触发重绘。
     * 为什么 total 单独传：空桶数组与全零桶（异常数据）都要能早退，不靠数组成员和推断。
     */
    fun setData(buckets: IntArray, total: Int) {
        this.buckets = buckets
        this.total = total
        invalidate()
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
            // 暖金渐变：顶亮 #F2C46B、底沉 #D9A441，纵向渐变贴合柱体升起方向；密度越高 alpha 越亮。
            barPaint.shader = LinearGradient(
                0f, top, 0f, h - bottomPad,
                0xFFF2C46B.toInt(), 0xFFD9A441.toInt(),
                android.graphics.Shader.TileMode.CLAMP
            )
            barPaint.alpha = (120 + 135 * density).toInt().coerceIn(120, 255)
            canvas.drawRoundRect(left, top, right, h - bottomPad, radius, radius, barPaint)
        }
    }
}
