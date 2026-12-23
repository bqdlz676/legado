package io.legado.app.core.emptystate.ornament.ring

import io.legado.app.core.emptystate.ornament.arc.ArcSegment
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 文字矩形（抽象像素）：左上缘 + 宽高；用于裁掉环压在文字区上的部分。
 */
data class TextRect(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
) {

    /** 点是否落在矩形内（半开区间）；宽高 ≤0 视为空矩形，不裁任何部分。 */
    fun contains(px: Int, py: Int): Boolean {
        val w = width.coerceAtLeast(0)
        val h = height.coerceAtLeast(0)
        return w > 0 && h > 0 && px >= x && px < x + w && py >= y && py < y + h
    }
}

/**
 * 环被文字区裁掉的部分：逐度采样环周，落在文字矩形内的角度剔除，
 * 连续未命中角度归并成保留弧段列表。采样步长固定 1 度，确定性可复现。
 */
object RingMask {

    /** 环周采样步长（度）；步长越小裁得越准，固定步长保证两次结果一致。 */
    private const val STEP_DEG: Int = 1

    /** 环周上 [angleDeg] 处的采样点坐标。 */
    fun pointAt(cx: Int, cy: Int, radius: Int, angleDeg: Int): Pair<Int, Int> {
        val rad = angleDeg * PI / 180
        val r = radius.coerceAtLeast(0)
        return Pair(cx + (r * cos(rad)).toInt(), cy + (r * sin(rad)).toInt())
    }

    /**
     * 剔除文字矩形覆盖的角度后，返回保留弧段 [startDeg, endDeg]；
     * 弧跨角为 0 或空矩形时原样保留 / 返空表。
     */
    fun mask(
        cx: Int,
        cy: Int,
        radius: Int,
        rect: TextRect,
        startDeg: Int,
        endDeg: Int,
    ): List<ArcSegment> {
        val rawSpan = endDeg - startDeg
        if (rawSpan <= 0) return emptyList()
        // 整周（起止差 360）不归一到 0；其余按 0..359 归一，兼容跨周传入。
        val span = if (rawSpan >= 360) 360 else ((rawSpan % 360) + 360) % 360

        val kept = BooleanArray(span) { deg ->
            val (px, py) = pointAt(cx, cy, radius, startDeg + deg * STEP_DEG)
            !rect.contains(px, py)
        }

        val result = mutableListOf<ArcSegment>()
        var i = 0
        while (i < span) {
            if (!kept[i]) { i++; continue }
            var j = i
            while (j + 1 < span && kept[j + 1]) j++
            result.add(ArcSegment(startDeg + i * STEP_DEG, startDeg + (j + 1) * STEP_DEG))
            i = j + 1
        }
        return result
    }
}
