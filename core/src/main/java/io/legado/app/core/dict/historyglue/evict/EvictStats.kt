package io.legado.app.core.dict.historyglue.evict

/**
 * 淘汰召回统计画像：跨轮累计的只读快照；与单次汰除回执解耦，不污染 [EvictOutcome]。
 *
 * 〔口径〕`keptCount` + `evictedCount` 约等于存活槽位数；`clearedRounds` 记录容量非正
 * 触发全汰的轮次，供上层识别配置异常与 LRU 压力。
 */
data class EvictStats(
    val rounds: Int,
    val slotCount: Int,
    val keptCount: Int,
    val evictedCount: Int,
    val blankCount: Int,
    val clearedRounds: Int,
) {

    companion object {
        /** 空画像：未记录任何一轮时的基线，字段全 0。 */
        val Empty: EvictStats = EvictStats(0, 0, 0, 0, 0, 0)

        /** 由各累计分量直接拼快照；分量不做二次归一，调用方负责口径一致。 */
        fun snapshot(
            rounds: Int,
            slotCount: Int,
            keptCount: Int,
            evictedCount: Int,
            blankCount: Int,
            clearedRounds: Int,
        ): EvictStats = EvictStats(rounds, slotCount, keptCount, evictedCount, blankCount, clearedRounds)
    }
}

/**
 * 淘汰画像累计器：逐轮 [record] 喂入结论，[snapshot] 出只读快照。
 * 纯内存、纯 JVM；不记日志、不读时钟、不持线程，累计状态私有于本实例。
 */
class EvictStatsRecorder {

    private var rounds: Int = 0
    private var slotCount: Int = 0
    private var keptCount: Int = 0
    private var evictedCount: Int = 0
    private var blankCount: Int = 0
    private var clearedRounds: Int = 0

    /** 记录一轮汰除结论；空态 / 全汰态也计入轮次，不丢轮次。 */
    fun record(outcome: EvictOutcome) {
        rounds += 1
        when (outcome) {
            is EvictOutcome.Kept -> {
                keptCount += outcome.kept.size
                evictedCount += outcome.evicted.size
                blankCount += outcome.trace.droppedBlanks.size
                slotCount += outcome.kept.size + outcome.evicted.size + outcome.trace.droppedBlanks.size
            }
            is EvictOutcome.Cleared -> {
                evictedCount += outcome.evicted.size
                slotCount += outcome.evicted.size
                clearedRounds += 1
            }
            is EvictOutcome.Empty -> {
                blankCount += outcome.droppedBlanks.size
                slotCount += outcome.droppedBlanks.size
            }
        }
    }

    /** 出当前快照；快照为不可变值，后续累计不再回写本快照。 */
    fun snapshot(): EvictStats = EvictStats.snapshot(
        rounds = rounds,
        slotCount = slotCount,
        keptCount = keptCount,
        evictedCount = evictedCount,
        blankCount = blankCount,
        clearedRounds = clearedRounds,
    )
}
