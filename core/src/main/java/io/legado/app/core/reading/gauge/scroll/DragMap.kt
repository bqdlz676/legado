package io.legado.app.core.reading.gauge.scroll

import io.legado.app.core.reading.gauge.tick.TickRange

/**
 * 像素位移 → 进度增量换算；纯函数，不持状态。
 *
 * 〔口径〕
 * - 位移非有限按 0；|位移| ≤ [ignorePx] 视为手抖，增量 0；忽略阈值非有限或负值钳到 0。
 * - 增量 = 位移 / 内段长度；内段 ≤ 0（空量程）增量 0，不除零。
 * - [apply] 以当前比值为底叠加增量，结果钳回 [0,1]；当前比值非有限按 0 计。
 */
object DragMap {

    /** 原始进度增量（可为负）；空量程或小位移返 0。 */
    fun deltaOf(dxPx: Double, range: TickRange, ignorePx: Double): Double {
        if (!dxPx.isFinite()) return 0.0
        val ignore = if (ignorePx.isFinite()) Math.max(0.0, ignorePx) else 0.0
        if (Math.abs(dxPx) <= ignore) return 0.0
        val inner = range.innerLengthPx
        if (inner <= 0.0) return 0.0
        return dxPx / inner
    }

    /** 叠加增量后的新比值；越界钳 [0,1]，不出负进度、不出满格之后。 */
    fun apply(current: Double, dxPx: Double, range: TickRange, ignorePx: Double): Double {
        val base = if (current.isFinite()) current.coerceIn(0.0, 1.0) else 0.0
        val next = base + deltaOf(dxPx, range, ignorePx)
        return next.coerceIn(0.0, 1.0)
    }
}
