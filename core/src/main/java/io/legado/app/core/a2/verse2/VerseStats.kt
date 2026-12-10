package io.legado.app.core.a2.verse2

/**
 * 格律检测画像只读快照。
 *
 * 为什么用不可变快照：计数在阅读链路里持续累加，直接暴露可变字段会让上层读到半
 * 更新状态；取快照时刻冻结一帧，各型次数与异常计数基于同一帧数字对账。
 *
 * @param detectedCount 参与格律检测的诗篇数（按篇计）
 * @param byKind 各格律型命中篇数；malformed 篇不入此表
 * @param malformedCount 句数/字数不符被判 malformed 的篇数
 * @param polyphoneCount 逐字判定中命中多音字的字数
 * @param unknownCount 逐字判定中表外/非汉字落 unknown 的字数
 */
data class VerseStats(
    val detectedCount: Long,
    val byKind: Map<MeterKind, Long>,
    val malformedCount: Long,
    val polyphoneCount: Long,
    val unknownCount: Long,
) {
    companion object {
        /** 空基线：计数归零、分型表为空，避免下游对 null 快照拆字段。 */
        val Empty: VerseStats = VerseStats(0, emptyMap(), 0, 0, 0)
    }
}

/**
 * 可变累加器：格律回执支路与逐字平仄支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么分两个入口：篇级回执来自格律检测器，字级 polyphone/unknown 来自平仄判定器，
 * 两路在不同时机到达；合在一个入口会强迫上层先凑齐再上报。
 */
class VerseStatsRecorder {

    private var detectedCount = 0L
    private var malformedCount = 0L
    private var polyphoneCount = 0L
    private var unknownCount = 0L
    private val byKind = mutableMapOf<MeterKind, Long>()

    /** 上报一篇格律检测：篇数 +1；匹配型入分型表，未匹配计入 malformed。 */
    fun recordMeter(report: MeterReport) {
        detectedCount++
        if (report.malformed || report.kind == null) {
            malformedCount++
            return
        }
        byKind[report.kind] = (byKind[report.kind] ?: 0L) + 1L
    }

    /** 上报一轮逐字平仄判定：按回执分流 polyphone / unknown。 */
    fun recordTones(outcomes: List<ToneOutcome>) {
        outcomes.forEach { outcome ->
            if (outcome.polyphone) polyphoneCount++
            if (outcome.unknown) unknownCount++
        }
    }

    /** 取当前计数只读快照；分型表冻结为普通 Map。 */
    fun snapshot(): VerseStats = VerseStats(
        detectedCount = detectedCount,
        byKind = byKind.toMap(),
        malformedCount = malformedCount,
        polyphoneCount = polyphoneCount,
        unknownCount = unknownCount,
    )
}
