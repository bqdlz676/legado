package io.legado.app.core.a2.compute2

/**
 * 文本度量画像只读快照。
 *
 * @param charCount 累计核定字符数
 * @param assumedCount 记 Assumed 的字符 / 片段数（含宽度表缺省与干净路径）
 * @param clampedCount 记 Clamped 的字符 / 片段数
 * @param invalidCount 记 Invalid 的字符 / 片段数
 * @param totalWidth 累计核定宽度
 * @param maxLineWidth 出现过的最大单行宽度；无记录为 0
 */
data class ComputeStats(
    val charCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val totalWidth: Double,
    val maxLineWidth: Double,
) {
    /** 退化条数合计：被夹取与判非法的条目之和，供上层一眼估算脏输入占比。 */
    val degradedCount: Long get() = clampedCount + invalidCount

    /** 干净条目占比：Assumed / 核定总数；无记录为 0，不除零。 */
    val cleanRatio: Double
        get() = if (charCount == 0L) 0.0 else assumedCount.toDouble() / charCount

    companion object {
        /** 空基线：计数归零、宽度归零，供初始帧与测试断言对账。 */
        val Empty: ComputeStats = ComputeStats(0, 0, 0, 0, 0.0, 0.0)
    }
}

/**
 * 度量画像累加器：字符度量与行片段同条到达，就地递增后冻结一帧快照。
 *
 * 为什么快照与累加器分开：累加器是可变热路径，快照是跨线程 / 跨阶段只读传递的值对象；
 * 分开后上层拿到快照就不必担心计数被后续测量改写，也不必为只读场景复制整份累加器。
 */
class ComputeStatsRecorder {

    private var charCount = 0L
    private var assumedCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L
    private var totalWidth = 0.0
    private var maxLineWidth = 0.0

    /** 上报一条字符度量结果，按状态归类并并入累计宽度。 */
    fun recordChar(outcome: MeasureOutcome<Double>, width: Double) {
        charCount++
        totalWidth += width
        when (outcome.state) {
            MeasureState.Assumed -> assumedCount++
            MeasureState.Clamped -> clampedCount++
            MeasureState.Invalid -> invalidCount++
        }
    }

    /** 上报一条行片段：按片段状态归类，按字符跨度计入字符数，并刷新最大行宽。 */
    fun recordSegment(segment: LineSegment) {
        val span = (segment.end - segment.start).coerceAtLeast(0)
        charCount += span
        totalWidth += segment.width
        when (segment.state) {
            MeasureState.Assumed -> assumedCount++
            MeasureState.Clamped -> clampedCount++
            MeasureState.Invalid -> invalidCount++
        }
        if (segment.width > maxLineWidth) {
            maxLineWidth = segment.width
        }
    }

    /** 取当前计数只读快照；无记录时各字段归零，不做任何除法。 */
    fun snapshot(): ComputeStats = ComputeStats(
        charCount = charCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
        totalWidth = totalWidth,
        maxLineWidth = maxLineWidth,
    )

    /** 清空累计计数，供同一累加器在新一轮排版周期复用，不必新建对象。 */
    fun reset() {
        charCount = 0L
        assumedCount = 0L
        clampedCount = 0L
        invalidCount = 0L
        totalWidth = 0.0
        maxLineWidth = 0.0
    }
}
