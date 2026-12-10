package io.legado.app.core.a2.clip2

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 轴对齐矩形：x/y 为左上角，w/h 为宽高。
 *
 * @param swapped 入参宽或高为负，已归一取正
 * @param invalid 宽高非法（非有限值或负值），归一仅为兜底，不参与几何结论
 */
data class ClipRect(
    val x: Double,
    val y: Double,
    val w: Double,
    val h: Double,
    val swapped: Boolean,
    val invalid: Boolean,
)

/**
 * 求交回执。
 *
 * @param rect 交集矩形；空交集时为零矩形 (0,0,0,0)
 * @param empty 两矩形不相交（含边相接：x2==x1 或 y2==y1 不算相交）
 * @param swapped 任一入参矩形宽高曾为负并归一
 * @param invalid 任一入参矩形自身非法
 */
data class IntersectResult(
    val rect: ClipRect,
    val empty: Boolean,
    val swapped: Boolean,
    val invalid: Boolean,
)

/**
 * 差集回执：被减矩形扣掉裁剪矩形后的残余分片（最多四条）。
 */
data class SubtractResult(
    val parts: List<ClipRect>,
    val invalid: Boolean,
)

/**
 * 矩形求交与差集：纯轴对齐几何，不接画布尺寸。
 */
object Rect {

    /** 负值宽高归一为正并双标 swapped/invalid；非有限值兜底为零矩形。 */
    fun normalize(x: Double, y: Double, w: Double, h: Double): ClipRect {
        val swapped = w < 0.0 || h < 0.0
        val invalid = !w.isFinite() || !h.isFinite() || w < 0.0 || h < 0.0
        val safeW = if (!w.isFinite()) 0.0 else abs(w)
        val safeH = if (!h.isFinite()) 0.0 else abs(h)
        return ClipRect(x, y, safeW, safeH, swapped = swapped, invalid = invalid)
    }

    /** 求交：x/y 取大、右/下边界取小；不相交返零矩形标 empty。 */
    fun intersect(a: ClipRect, b: ClipRect): IntersectResult {
        val invalid = a.invalid || b.invalid
        val x1 = max(a.x, b.x)
        val y1 = max(a.y, b.y)
        val x2 = min(a.x + a.w, b.x + b.w)
        val y2 = min(a.y + a.h, b.y + b.h)
        if (x2 <= x1 || y2 <= y1) {
            return IntersectResult(
                rect = ClipRect(0.0, 0.0, 0.0, 0.0, swapped = false, invalid = invalid),
                empty = true,
                swapped = a.swapped || b.swapped,
                invalid = invalid,
            )
        }
        return IntersectResult(
            rect = ClipRect(x1, y1, x2 - x1, y2 - y1, swapped = false, invalid = invalid),
            empty = false,
            swapped = a.swapped || b.swapped,
            invalid = invalid,
        )
    }

    /**
     * 差集：b 完全落在 a 内时残余为左/右/上/下四条；不相交时残余仍是 a 本身。
     *
     * 为什么先判相交再分片：不相交时四条裁剪会把 a 重复切出多份，差集口径就错了。
     */
    fun subtract(a: ClipRect, b: ClipRect): SubtractResult {
        val invalid = a.invalid || b.invalid
        if (intersect(a, b).empty) {
            return SubtractResult(parts = listOf(a), invalid = invalid)
        }
        val parts = mutableListOf<ClipRect>()
        val aRight = a.x + a.w
        val aBottom = a.y + a.h
        val bRight = b.x + b.w
        val bBottom = b.y + b.h
        if (b.x > a.x) {
            parts.add(ClipRect(a.x, a.y, b.x - a.x, a.h, swapped = false, invalid = invalid))
        }
        if (bRight < aRight) {
            parts.add(ClipRect(bRight, a.y, aRight - bRight, a.h, swapped = false, invalid = invalid))
        }
        val stripX = max(a.x, b.x)
        val stripW = min(aRight, bRight) - stripX
        if (b.y > a.y && stripW > 0.0) {
            parts.add(ClipRect(stripX, a.y, stripW, b.y - a.y, swapped = false, invalid = invalid))
        }
        if (bBottom < aBottom && stripW > 0.0) {
            parts.add(ClipRect(stripX, bBottom, stripW, aBottom - bBottom, swapped = false, invalid = invalid))
        }
        return SubtractResult(parts = parts, invalid = invalid)
    }
}
