package io.legado.app.core.a2.escape2

/**
 * 转义画像只读快照。
 *
 * 为什么按体例分项计数：上层要对账「实体 / 百分号 / 反斜杠各替换几处，
 * 非法序列几条，推定 / 钳制 / 非法各几轮」，混在一个替换总数里无法定位兜底环节。
 *
 * @param rounds 入解轮次
 * @param substitutionCount 成功替换序列总数
 * @param entityCount HTML 实体替换数
 * @param percentCount 百分号解码组数
 * @param backslashCount 反斜杠转义还原数
 * @param invalidSequenceCount 未识别 / 非法序列条数
 * @param assumedCount 推定态轮次
 * @param clampedCount 钳制态轮次
 * @param invalidCount 非法态轮次
 */
data class EscapeStats2(
    val rounds: Int,
    val substitutionCount: Int,
    val entityCount: Int,
    val percentCount: Int,
    val backslashCount: Int,
    val invalidSequenceCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: EscapeStats2 = EscapeStats2(0, 0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            substitutionCount: Int,
            entityCount: Int,
            percentCount: Int,
            backslashCount: Int,
            invalidSequenceCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): EscapeStats2 = EscapeStats2(
            rounds = rounds,
            substitutionCount = substitutionCount,
            entityCount = entityCount,
            percentCount = percentCount,
            backslashCount = backslashCount,
            invalidSequenceCount = invalidSequenceCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：各次解码回执就地递增，取 [snapshot] 冻结一帧上报。
 */
class EscapeStats2Recorder {

    private var rounds = 0
    private var substitutionCount = 0
    private var entityCount = 0
    private var percentCount = 0
    private var backslashCount = 0
    private var invalidSequenceCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一次整份解码回执。 */
    fun recordReport(report: EscapeReport2) {
        rounds++
        substitutionCount += report.tokens.size
        entityCount += report.tokens.count { it.kind == EscapeKind2.HTML_ENTITY }
        percentCount += report.tokens.count { it.kind == EscapeKind2.PERCENT }
        backslashCount += report.tokens.count { it.kind == EscapeKind2.BACKSLASH }
        invalidSequenceCount += report.invalidSequences.size
        when (report.mark) {
            EscapeMark2.ASSUMED -> assumedCount++
            EscapeMark2.CLAMPED -> clampedCount++
            EscapeMark2.INVALID -> invalidCount++
            EscapeMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): EscapeStats2 = EscapeStats2.snapshot(
        rounds = rounds,
        substitutionCount = substitutionCount,
        entityCount = entityCount,
        percentCount = percentCount,
        backslashCount = backslashCount,
        invalidSequenceCount = invalidSequenceCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
