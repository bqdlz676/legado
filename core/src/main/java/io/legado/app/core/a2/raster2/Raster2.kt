package io.legado.app.core.a2.raster2

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 三态探针标记：栅格化结果的收口口径。
 *
 * - [ASSUMED]：形状正常出栅，且（若给了裁剪框）全部像素都落在框内。
 * - [CLAMPED]：给了裁剪框，框外像素被剔除；回执只保留框内像素。
 * - [INVALID]：形状参数退化（宽 / 高 ≤0、半径 <0），结果为空集。
 */
enum class Raster2Probe2 { ASSUMED, CLAMPED, INVALID }

/** 栅格像素：整数坐标点。 */
data class Raster2Pixel2(val x: Int, val y: Int)

/** 裁剪框：整数轴对齐矩形，闭区间。 */
data class Raster2Box2(val minX: Int, val minY: Int, val maxX: Int, val maxY: Int) {
    fun contains(x: Int, y: Int): Boolean = x in minX..maxX && y in minY..maxY
}

/**
 * 栅格化回执：像素序列、三态标记与形状备注。
 *
 * @param pixels 栅格化（并按裁剪框剔除）后的像素序列
 * @param probe 三态标记
 * @param note 形状体例备注，便于对账追溯
 */
data class Raster2Result2(
    val pixels: List<Raster2Pixel2>,
    val probe: Raster2Probe2,
    val note: String,
)

/**
 * 简易栅格化内核：Bresenham 线段、矩形填充、扫描线圆填充。
 *
 * 本件只产整数坐标像素，不持有帧缓冲、不绘制、不接图形库；裁剪框为可选入参，
 * 不传时像素全量返回。
 */
object Raster2 {

    /**
     * Bresenham 直线栅格化；两端点相同返单点；反向端点出像素集合相同。
     *
     * @param clip 可选裁剪框；给定时框外像素剔除，剔除发生即标 CLAMPED
     */
    fun line(
        x0: Int, y0: Int, x1: Int, y1: Int,
        clip: Raster2Box2? = null,
    ): Raster2Result2 {
        val pixels = mutableListOf<Raster2Pixel2>()
        val dx = abs(x1 - x0)
        val dy = abs(y1 - y0)
        val sx = if (x0 < x1) 1 else -1
        val sy = if (y0 < y1) 1 else -1
        var err = dx - dy
        var x = x0
        var y = y0
        while (true) {
            pixels.add(Raster2Pixel2(x, y))
            if (x == x1 && y == y1) break
            val e2 = 2 * err
            if (e2 > -dy) {
                err -= dy
                x += sx
            }
            if (e2 < dx) {
                err += dx
                y += sy
            }
        }
        return finish(pixels, clip, "line", degenerate = false)
    }

    /**
     * 矩形填充；宽或高 ≤0 收口 INVALID 空集。像素按行优先顺序产出。
     */
    fun rect(
        x: Int, y: Int, w: Int, h: Int,
        clip: Raster2Box2? = null,
    ): Raster2Result2 {
        if (w <= 0 || h <= 0) {
            return Raster2Result2(emptyList(), Raster2Probe2.INVALID, "rect degenerate")
        }
        val pixels = ArrayList<Raster2Pixel2>(w * h)
        for (yy in y until y + h) {
            for (xx in x until x + w) {
                pixels.add(Raster2Pixel2(xx, yy))
            }
        }
        return finish(pixels, clip, "rect", degenerate = false)
    }

    /**
     * 圆填充：扫描线法，每行横向取 √(r²−dy²) 的整数半宽。
     * 半径 <0 收口 INVALID；半径 0 返单点圆心。
     */
    fun circle(
        cx: Int, cy: Int, radius: Int,
        clip: Raster2Box2? = null,
    ): Raster2Result2 {
        if (radius < 0) {
            return Raster2Result2(emptyList(), Raster2Probe2.INVALID, "circle negative radius")
        }
        if (radius == 0) {
            return finish(
                listOf(Raster2Pixel2(cx, cy)),
                clip,
                "circle dot",
                degenerate = false,
            )
        }
        val pixels = mutableListOf<Raster2Pixel2>()
        val r2 = radius * radius
        for (dy in -radius..radius) {
            val half = sqrt((r2 - dy * dy).toDouble()).toInt()
            for (dx in -half..half) {
                pixels.add(Raster2Pixel2(cx + dx, cy + dy))
            }
        }
        return finish(pixels, clip, "circle", degenerate = false)
    }

    /** 统一收口：退化空集标 INVALID；裁剪剔除发生标 CLAMPED；否则 ASSUMED。 */
    private fun finish(
        raw: List<Raster2Pixel2>,
        clip: Raster2Box2?,
        note: String,
        degenerate: Boolean,
    ): Raster2Result2 {
        if (degenerate) return Raster2Result2(emptyList(), Raster2Probe2.INVALID, note)
        if (clip == null) return Raster2Result2(raw, Raster2Probe2.ASSUMED, note)
        val kept = raw.filter { clip.contains(it.x, it.y) }
        val probe = if (kept.size != raw.size) Raster2Probe2.CLAMPED else Raster2Probe2.ASSUMED
        return Raster2Result2(kept, probe, note)
    }
}
