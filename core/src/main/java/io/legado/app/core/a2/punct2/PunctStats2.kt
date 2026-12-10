package io.legado.app.core.a2.punct2

/**
 * 标点空白画像只读快照。
 *
 * 为什么按规整步骤分列计数：上层要能区分「归一了多少标点」与「压了多少叠用」，
 * 两类信号的调参方向不同（归一靠对照表，压缩靠上限），混在一起无法对账。
 *
 * @param rounds 规整轮次
 * @param convertedCount 半角归全角个数
 * @param collapsedRunCount 叠用压缩段数
 * @param strippedIndentCount 段首缩进剥离字符数
 * @param invisibleRemovedCount 不可见字符清除个数
 * @param compressedCount 段内空白压缩字符数
 * @param assumedCount 推定条目数
 * @param clampedCount 钳制条目数
 * @param invalidCount 非法条目数
 */
data class PunctStats2(
    val rounds: Int,
    val convertedCount: Int,
    val collapsedRunCount: Int,
    val strippedIndentCount: Int,
    val invisibleRemovedCount: Int,
    val compressedCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: PunctStats2 = PunctStats2(0, 0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            convertedCount: Int,
            collapsedRunCount: Int,
            strippedIndentCount: Int,
            invisibleRemovedCount: Int,
            compressedCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): PunctStats2 = PunctStats2(
            rounds = rounds,
            convertedCount = convertedCount,
            collapsedRunCount = collapsedRunCount,
            strippedIndentCount = strippedIndentCount,
            invisibleRemovedCount = invisibleRemovedCount,
            compressedCount = compressedCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：逐段回执就地递增，取 [snapshot] 冻结一帧上报。
 */
class PunctStats2Recorder {

    private var rounds = 0
    private var convertedCount = 0
    private var collapsedRunCount = 0
    private var strippedIndentCount = 0
    private var invisibleRemovedCount = 0
    private var compressedCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一段规整回执，按步骤分列累计。 */
    fun record(report: PunctReport2) {
        rounds++
        convertedCount += report.fullWidthConverted
        collapsedRunCount += report.collapsedRuns
        strippedIndentCount += report.leadingIndentStripped
        invisibleRemovedCount += report.invisibleRemoved
        compressedCount += report.whitespaceCompressed
        when (report.mark) {
            Mark2.ASSUMED -> assumedCount++
            Mark2.CLAMPED -> clampedCount++
            Mark2.INVALID -> invalidCount++
            else -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): PunctStats2 = PunctStats2.snapshot(
        rounds = rounds,
        convertedCount = convertedCount,
        collapsedRunCount = collapsedRunCount,
        strippedIndentCount = strippedIndentCount,
        invisibleRemovedCount = invisibleRemovedCount,
        compressedCount = compressedCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
