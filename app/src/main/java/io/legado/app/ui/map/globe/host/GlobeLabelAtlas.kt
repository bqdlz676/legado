package io.legado.app.ui.map.globe.host

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import io.legado.app.ui.map.globe.data.SeedAtlas
import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * 地名标签 atlas（切片 20 · 20-8）：把 SeedAtlas 全部地名一次性预渲染进一张 ARGB_8888 纹理，
 * 之后每帧每个可见地名只做一次 drawBitmap（贴图），不再逐条 drawText 走文本测量与字形绘制。
 *
 * 失效条件：textSize 或文字颜色变化时整张重建（recycle 旧图）；空名单返回 false 不建图。
 * 绘制口径与直接 drawText 对齐：以传入的 (x, baselineY) 为左对齐基线锚点，透明度由 paint.alpha 取 0..255。
 */
internal object GlobeLabelAtlas {

    private class Entry(val src: Rect, val ascent: Float)

    private var atlas: Bitmap? = null
    private var bakedTextSize: Float = -1f
    private var bakedColor: Int = 0
    private val entries = HashMap<String, Entry>(64)
    /** 烘焙画笔 / 贴图目标框：lazy 防止纯 JVM 单测触碰本 object 时初始化 mockable Android 对象。 */
    private class Scratch {
        val bakePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val dst = RectF()
    }
    private val scratch by lazy { Scratch() }
    private val bakePaint get() = scratch.bakePaint
    private val dst get() = scratch.dst

    private fun ensure(textSize: Float, color: Int): Boolean {
        if (atlas != null && bakedTextSize == textSize && bakedColor == color) return true
        atlas?.recycle()
        atlas = null
        entries.clear()
        val names = SeedAtlas.places.map { it.name }.distinct()
        if (names.isEmpty()) return false
        bakePaint.textSize = textSize
        bakePaint.color = color
        bakePaint.textAlign = Paint.Align.LEFT
        val fm = bakePaint.fontMetrics
        val pad = 2
        val lineH = ceil((fm.descent - fm.ascent).toDouble()).toInt().coerceAtLeast(1)
        val cellH = lineH + pad * 2
        val widths = IntArray(names.size) { i ->
            ceil(bakePaint.measureText(names[i]).toDouble()).toInt().coerceAtLeast(1) + pad * 2
        }
        var totalArea = 0L
        for (w in widths) totalArea += w.toLong() * cellH
        val widest = widths.maxOrNull() ?: 1
        val atlasW = ceil(sqrt(totalArea.toDouble())).toInt().coerceAtLeast(widest).coerceAtMost(2048)
        val xs = IntArray(names.size)
        val ys = IntArray(names.size)
        var cx = 0
        var cy = 0
        for (i in names.indices) {
            val w = widths[i]
            if (cx + w > atlasW && cx > 0) {
                cx = 0
                cy += cellH
            }
            xs[i] = cx
            ys[i] = cy
            cx += w
        }
        val atlasH = (cy + cellH).coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(atlasW, atlasH, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        for (i in names.indices) {
            val left = xs[i]
            val top = ys[i]
            c.drawText(names[i], (left + pad).toFloat(), top + pad - fm.ascent, bakePaint)
            val w = widths[i] - pad * 2
            entries[names[i]] = Entry(
                src = Rect(left + pad, top + pad, left + pad + w, top + pad + lineH),
                ascent = fm.ascent,
            )
        }
        atlas = bmp
        bakedTextSize = textSize
        bakedColor = color
        return true
    }

    /**
     * 画一个地名：与 LabelScheme / EarthGlobePass 原 drawText(name, x, baselineY, paint) 同锚点。
     * atlas 未命中的名字回落原生 drawText，保证不丢字。
     */
    fun draw(canvas: Canvas, name: String, x: Float, baselineY: Float, paint: Paint, alpha: Int) {
        val a = alpha.coerceIn(0, 255)
        if (ensure(paint.textSize, paint.color)) {
            val e = entries[name]
            val bmp = atlas
            if (e != null && bmp != null) {
                paint.alpha = a
                dst.set(x, baselineY + e.ascent, x + e.src.width(), baselineY + e.ascent + e.src.height())
                canvas.drawBitmap(bmp, e.src, dst, paint)
                return
            }
        }
        paint.alpha = a
        canvas.drawText(name, x, baselineY, paint)
    }
}
