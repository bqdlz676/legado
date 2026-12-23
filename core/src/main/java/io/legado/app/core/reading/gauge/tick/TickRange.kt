package io.legado.app.core.reading.gauge.tick

/**
 * 进度条几何量程：总长 [lengthPx] 与首尾内缩 [insetStartPx] / [insetEndPx]；纯 JVM 不可变纯数据。
 *
 * 〔口径〕
 * - 总长或内缩为非有限值时回落 0；负值先钳到 0，不抛异常。
 * - 首尾内缩之和不得超过总长：超出时先钳首内缩到总长，尾内缩再吃到余量为止，
 *   保证内段长度 [innerLengthPx] ≥ 0，不出现负量程。
 * - 内段起点 [leftPx] = 首内缩，内段终点 [rightPx] = 总长 − 尾内缩；点位判定为闭区间，端点含等号。
 * - 总长 ≤ 0 视为空量程：内段长度 0，[contains] 一律 false。
 */
data class TickRange(
    val lengthPx: Double,
    val insetStartPx: Double,
    val insetEndPx: Double,
) {

    /** 内段可用长度；内缩合计超总长时回落 0。 */
    val innerLengthPx: Double get() = Math.max(0.0, lengthPx - insetStartPx - insetEndPx)

    /** 内段左端点（含）。 */
    val leftPx: Double get() = insetStartPx

    /** 内段右端点（含）。 */
    val rightPx: Double get() = lengthPx - insetEndPx

    /** 像素是否落在内段闭区间；空量程或非有限像素返 false。 */
    fun contains(px: Double): Boolean {
        if (lengthPx <= 0.0 || !px.isFinite()) return false
        return px >= leftPx && px <= rightPx
    }

    companion object {
        /** 空量程：全零，避免 0 被误读成「有一条可放刻度的条」。 */
        val Empty: TickRange = TickRange(0.0, 0.0, 0.0)

        /** 组装并钳制；脏入参贴到最近合法几何，不抛异常。 */
        fun of(lengthPx: Double, insetStartPx: Double, insetEndPx: Double): TickRange {
            val length = if (lengthPx.isFinite()) Math.max(0.0, lengthPx) else 0.0
            val start = if (insetStartPx.isFinite()) Math.max(0.0, insetStartPx) else 0.0
            val end = if (insetEndPx.isFinite()) Math.max(0.0, insetEndPx) else 0.0
            val cappedStart = Math.min(start, length)
            val cappedEnd = Math.min(end, length - cappedStart)
            return TickRange(length, cappedStart, cappedEnd)
        }
    }
}
