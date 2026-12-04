package io.legado.app.core.text.layout.hairline

/**
 * 一段虚线段（沿线条方向的局部坐标）。
 *
 * @property startPx 段起点（相对线条起点）。
 * @property lengthPx 段长；首段扣掉相位偏移后，短于常规 dash。
 */
data class DashSegment(val startPx: Float, val lengthPx: Float)

/**
 * 虚线排布回执：段列 + 非法 / 超上限 / 相位越界留痕。
 *
 * @property segments 从线条起点排到终点的段列；超上限时为截断后的前段。
 * @property invalid dashPx / gapPx ≤0 判非法、回落默认时为真。
 * @property overCap 段数超 [SEGMENT_CAP] 被截断时为真。
 * @property clamped 相位越界、按周期归一化时为真。
 */
data class DottedResult(
    val segments: List<DashSegment>,
    val invalid: Boolean,
    val overCap: Boolean,
    val clamped: Boolean,
) {
    /** 实际段列长度；截断前的理论段数只用于本回执留痕，不外推。 */
    val segmentCount: Int get() = segments.size

    companion object {
        /** 默认 dash（px）：非法输入回落用。 */
        const val DEFAULT_DASH_PX: Float = 4f

        /** 默认 gap（px）：非法输入回落用。 */
        const val DEFAULT_GAP_PX: Float = 4f

        /** 单条线虚线段数上限：目录引导点这类长线防段列爆内存。 */
        const val SEGMENT_CAP: Int = 4000

        /**
         * 沿长度 [lengthPx] 排布 dash/gap 虚线；[phase] 为起点相位（沿周期的偏移量）。
         *
         * - dashPx / gapPx ≤0 / 非有限判 [invalid]，回落默认 dash/gap；
         * - 段数超 [SEGMENT_CAP] 截断并标 [overCap]；
         * - phase 越界按周期归一化并标 [clamped]；
         * - 首段长度扣相位偏移：起点落在 dash 中段时，可见首段 = dash − phase，
         *   否则翻页重排时起点处两段叠印成双实线头。
         */
        fun dotted(lengthPx: Float, dashPx: Float, gapPx: Float, phase: Float): DottedResult {
            val invalid = !dashPx.isFinite() || dashPx <= 0f ||
                !gapPx.isFinite() || gapPx <= 0f
            val dash = if (invalid) DEFAULT_DASH_PX else dashPx
            val gap = if (invalid) DEFAULT_GAP_PX else gapPx
            val period = dash + gap

            val rawPhase = if (phase.isFinite()) phase else 0f
            val clamped = rawPhase < 0f || rawPhase >= period
            val normalizedPhase = (((rawPhase % period) + period) % period)

            val length = if (lengthPx.isFinite() && lengthPx > 0f) lengthPx else 0f

            val planned = ArrayList<DashSegment>()
            var pos = 0f
            var cursor = normalizedPhase

            while (pos < length && planned.size < SEGMENT_CAP) {
                if (cursor < dash) {
                    // 起点落在 dash 段内：首段可见长 = dash − cursor。
                    val segLen = minOf(dash - cursor, length - pos)
                    if (segLen > 0f) planned.add(DashSegment(pos, segLen))
                    pos += segLen
                    cursor = dash
                } else {
                    // 起点落在 gap 段内：先补完周期内剩余 gap。
                    val gapLeft = period - cursor
                    pos += gapLeft
                    cursor = 0f
                }
            }

            val overCap = planned.size >= SEGMENT_CAP && pos < length
            return DottedResult(
                segments = planned,
                invalid = invalid,
                overCap = overCap,
                clamped = clamped,
            )
        }
    }
}
