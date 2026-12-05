package io.legado.app.core.a2.warp2

/**
 * warp2 统计画像只读快照。
 *
 * @param rounds 变换 / 点列上报总次数
 * @param pointCount 累计参与变换的点数
 * @param plainCount 正常态次数
 * @param assumedCount 兜底推定态次数
 * @param clampedCount 越界钳制态次数
 * @param invalidCount 非法输入态次数
 */
data class Warp2Stats2(
    val rounds: Long,
    val pointCount: Long,
    val plainCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Warp2Stats2 = Warp2Stats2(0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：单点回执与点列回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；变换与边界口径归 [Warp2]。实例私有状态，不构成可变全局。
 */
class Warp2Stats2Recorder {

    private var rounds = 0L
    private var pointCount = 0L
    private var plainCount = 0L
    private var assumedCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L

    /** 上报一条单点变换回执。 */
    fun recordPoint(point: WarpPoint2) {
        rounds++
        bucket(point.mark)
    }

    /** 上报一条点列变换回执。 */
    fun recordField(field: WarpField2) {
        rounds++
        pointCount += field.points.size
        bucket(field.mark)
    }

    private fun bucket(mark: Mark2) {
        when (mark) {
            Mark2.PLAIN -> plainCount++
            Mark2.ASSUMED -> assumedCount++
            Mark2.CLAMPED -> clampedCount++
            Mark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Warp2Stats2 =
        Warp2Stats2(
            rounds = rounds,
            pointCount = pointCount,
            plainCount = plainCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
}
