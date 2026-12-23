package io.legado.app.core.reading.gauge.tick

/**
 * 进度比值 0..1 ↔ 条上像素位的双向映；纯函数，不持状态。
 *
 * 〔口径〕
 * - 比值非有限（NaN / ±Inf）一律回落 0；有限值先钳 [0,1]，端点含等号。
 * - 正向：像素 = 内段起点 + 比值 × 内段长度；空量程（内段 ≤ 0）落在内段起点。
 * - 反向：像素先钳进内段闭区间再折算；空量程或非有限像素返 0。
 */
object TickPlace {

    /** 0..1 比值 → 内段像素位；非有限比值回落 0。 */
    fun place(ratio: Double, range: TickRange): Double {
        val r = if (ratio.isFinite()) ratio.coerceIn(0.0, 1.0) else 0.0
        return range.leftPx + r * range.innerLengthPx
    }

    /** 内段像素位 → 0..1 比值；空量程返 0，像素越界先钳回闭区间。 */
    fun ratioAt(px: Double, range: TickRange): Double {
        if (range.innerLengthPx <= 0.0 || !px.isFinite()) return 0.0
        val clamped = px.coerceIn(range.leftPx, range.rightPx)
        return ((clamped - range.leftPx) / range.innerLengthPx).coerceIn(0.0, 1.0)
    }
}
