package io.legado.app.ui.book.read.sharecard

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color

/**
 * 多张卡位图纵向拼接为一张长图（三期长图拼接）。
 *
 * 口径：
 *  - 取最宽卡面为长图宽，其余卡水平居中叠放，不缩放、不裁剪；
 *  - 卡间留绢色留白，底色与卡片绢帛底同口径暖绢；
 *  - 本件只叠图，不回收输入位图（生命周期由导出链统一收口）；不编码、不落盘。
 */
object ShareCardStitcher {

    /** 绢帛底色（与 `CardCommandBuilder.COLOR_PAPER` 同口径 RGB）。 */
    private val PAPER_BG: Int = Color.rgb(247, 241, 227)

    /**
     * 纵向拼接。
     *
     * @param bitmaps 待拼卡位图；空表返回 null。
     * @param gapPx 卡间留白（px）；负值钳 0。
     * @return 拼好的 ARGB_8888 长图位图；无输入为 null。
     */
    fun stitch(bitmaps: List<Bitmap>, gapPx: Int): Bitmap? {
        if (bitmaps.isEmpty()) return null
        val width = bitmaps.maxOf { it.width }
        val gap = gapPx.coerceAtLeast(0)
        val gutter = gap * (bitmaps.size - 1).coerceAtLeast(0)
        val totalHeight = bitmaps.sumOf { it.height } + gutter

        val result = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(PAPER_BG)

        var y = 0
        bitmaps.forEach { bitmap ->
            val x = (width - bitmap.width) / 2f
            canvas.drawBitmap(bitmap, x, y.toFloat(), null)
            y += bitmap.height + gap
        }
        return result
    }
}
