package io.legado.app.core.a2.clip2

import kotlin.math.max
import kotlin.math.min

/**
 * 脏矩形合并回执。
 *
 * @param merged 合并后的矩形清单
 * @param oversizedCount 合并后面积超过画布、已钳到画布边界的矩形数
 * @param invalidCount 阈值或画布尺寸非法（阈值 <0 取 0；画布非有限/非正）的批次计数
 */
data class MergeResult(
    val merged: List<ClipRect>,
    val oversizedCount: Int,
    val invalidCount: Int,
)

/**
 * 脏区合并器：相交或相邻（两轴间距均 ≤ 阈值）的矩形并成一块。
 *
 * 为什么合并判据要求两轴同时贴近：只看一轴会把上下相隔很远的两条横条并成高矩形，
 * 脏区面积被虚抬，重绘范围随之放大。
 */
object Dirty {

    fun merge(
        rects: List<ClipRect>,
        threshold: Double,
        canvasW: Double,
        canvasH: Double,
    ): MergeResult {
        // 阈值非法按 0 处理：退化为只合并真正相交的矩形，不抛异常。
        val thresholdInvalid = !threshold.isFinite() || threshold < 0.0
        val effThreshold = if (thresholdInvalid) 0.0 else threshold
        val canvasInvalid = !canvasW.isFinite() || !canvasH.isFinite() || canvasW <= 0.0 || canvasH <= 0.0
        val invalidCount = if (thresholdInvalid || canvasInvalid) 1 else 0

        val working = rects.toMutableList()
        var changed = true
        while (changed) {
            changed = false
            outer@ for (i in working.indices) {
                for (j in i + 1 until working.size) {
                    if (mergeable(working[i], working[j], effThreshold)) {
                        val union = union(working[i], working[j])
                        working.removeAt(j)
                        working.removeAt(i)
                        working.add(union)
                        changed = true
                        break@outer
                    }
                }
            }
        }

        var oversized = 0
        val merged = working.map { rect ->
            if (!canvasInvalid && rect.w * rect.h > canvasW * canvasH) {
                oversized++
                clampToCanvas(rect, canvasW, canvasH)
            } else {
                rect
            }
        }
        return MergeResult(merged = merged, oversizedCount = oversized, invalidCount = invalidCount)
    }

    private fun mergeable(a: ClipRect, b: ClipRect, threshold: Double): Boolean =
        gapX(a, b) <= threshold && gapY(a, b) <= threshold

    private fun gapX(a: ClipRect, b: ClipRect): Double =
        max(0.0, max(a.x, b.x) - min(a.x + a.w, b.x + b.w))

    private fun gapY(a: ClipRect, b: ClipRect): Double =
        max(0.0, max(a.y, b.y) - min(a.y + a.h, b.y + b.h))

    private fun union(a: ClipRect, b: ClipRect): ClipRect {
        val x = min(a.x, b.x)
        val y = min(a.y, b.y)
        val w = max(a.x + a.w, b.x + b.w) - x
        val h = max(a.y + a.h, b.y + b.h) - y
        return ClipRect(x, y, w, h, swapped = false, invalid = a.invalid || b.invalid)
    }

    /** 超画布矩形裁回画布内：与 [0,0,canvasW,canvasH] 求交，不保留画布外分量。 */
    private fun clampToCanvas(rect: ClipRect, canvasW: Double, canvasH: Double): ClipRect {
        val x1 = max(rect.x, 0.0)
        val y1 = max(rect.y, 0.0)
        val x2 = min(rect.x + rect.w, canvasW)
        val y2 = min(rect.y + rect.h, canvasH)
        return ClipRect(x1, y1, max(0.0, x2 - x1), max(0.0, y2 - y1), swapped = false, invalid = rect.invalid)
    }
}
