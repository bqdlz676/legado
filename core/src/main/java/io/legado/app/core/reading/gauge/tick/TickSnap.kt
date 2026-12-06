package io.legado.app.core.reading.gauge.tick

/**
 * 刻度吸附：找最近刻度，阈值内吸附过去，否则保留原位；纯函数。
 *
 * 〔口径〕
 * - 入参像素非有限回落 0；刻度表为空时原样返回入参，不抛异常。
 * - 阈值非有限或负值钳到 0；距离 ≤ 阈值（含等号）即吸附到最近刻度，超出阈值保留原位。
 * - 刻度表内混入非有限刻度时跳过该点，不参与最近比较。
 */
object TickSnap {

    fun snap(px: Double, ticks: List<Double>, thresholdPx: Double): Double {
        if (!px.isFinite()) return 0.0
        if (ticks.isEmpty()) return px
        val threshold = if (thresholdPx.isFinite()) Math.max(0.0, thresholdPx) else 0.0

        var best = ticks.firstOrNull { it.isFinite() } ?: return px
        var bestDist = Math.abs(px - best)
        for (tick in ticks) {
            if (!tick.isFinite()) continue
            val dist = Math.abs(px - tick)
            if (dist < bestDist) {
                bestDist = dist
                best = tick
            }
        }
        return if (bestDist <= threshold) best else px
    }
}
