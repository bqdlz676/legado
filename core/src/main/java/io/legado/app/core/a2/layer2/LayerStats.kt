package io.legado.app.core.a2.layer2

/**
 * 图层栈与合成支路的只读统计快照。
 *
 * @param layerCount 入栈图层总数
 * @param tieCount 同 z 并列条目数
 * @param clampedCount alpha 越界被钳制的合成次数
 * @param overflowCount 通道峰值越 1 的合成次数
 * @param invalidCount 栈层非法（非有限 z）与合成非法（非有限入参）合计次数
 * @param averageAlpha 入栈图层不透明度均值（越界先钳 0..1 再求和）
 * @param visibleRatio 可见层占比；空基线为 0，不除零
 */
data class LayerStats(
    val layerCount: Long,
    val tieCount: Long,
    val clampedCount: Long,
    val overflowCount: Long,
    val invalidCount: Long,
    val averageAlpha: Double,
    val visibleRatio: Double,
) {
    companion object {
        /** 空基线：计数归零、比率为 0，避免下游对 null 快照拆字段。 */
        val Empty: LayerStats = LayerStats(0, 0, 0, 0, 0, 0.0, 0.0)
    }
}

/**
 * 可变累加器：栈支路与合成支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么均值不在累加器里即时算：alpha 随图层陆续入栈，中途读均值会被早期样本
 * 拉偏；只留求和与计数，快照时刻一次性除。
 */
class LayerStatsRecorder {

    private var layerCount = 0L
    private var tieCount = 0L
    private var clampedCount = 0L
    private var overflowCount = 0L
    private var invalidCount = 0L
    private var alphaSum = 0.0
    private var visibleCount = 0L

    /** 上报一帧栈编排：逐条目分流 tie/invalid/可见性，并累加不透明度。 */
    fun recordStack(frame: StackFrame) {
        frame.entries.forEach { entry ->
            layerCount++
            if (entry.tied) tieCount++
            if (entry.invalid) invalidCount++
            alphaSum += entry.layer.alpha.coerceIn(0.0, 1.0)
            if (entry.layer.visible) visibleCount++
        }
    }

    /** 上报一次合成：分流 clamped/overflow/invalid。 */
    fun recordBlend(result: BlendResult) {
        if (result.clamped) clampedCount++
        if (result.overflow) overflowCount++
        if (result.invalid) invalidCount++
    }

    /** 取当前计数只读快照；空基线比率归零，不做除零。 */
    fun snapshot(): LayerStats = LayerStats(
        layerCount = layerCount,
        tieCount = tieCount,
        clampedCount = clampedCount,
        overflowCount = overflowCount,
        invalidCount = invalidCount,
        averageAlpha = if (layerCount == 0L) 0.0 else alphaSum / layerCount,
        visibleRatio = if (layerCount == 0L) 0.0 else visibleCount.toDouble() / layerCount,
    )
}
