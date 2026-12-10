package io.legado.app.core.a2.speech2

/**
 * 朗读分块只读统计快照：归并结束后任何操作都不改这份数值；后续新并入的块，
 * 在下次读快照时才计入。
 *
 * @param chunkCount 有效朗读块数
 * @param resplitCount 被二次切开的原句条数（标 resplit 的块对应口径）
 * @param clampedCount 高亮区间或停顿被收口的标记条数
 * @param invalidCount 目标时长非法被判 Invalid 的批次条数
 * @param totalDuration 全部有效块时长合计（秒）
 * @param avgChunkDuration 平均块时长 = 总时长 / 块数；空集为 0，不做除零
 */
data class SpeechStats(
    val chunkCount: Int,
    val resplitCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val totalDuration: Double,
    val avgChunkDuration: Double,
) {

    companion object {

        /** 空朗读归零快照：所有计数为 0，均值为 0。
         *  为什么显式造一份而不是留空引用：上层展示统计时不必再判空，空集口径唯一。 */
        val Empty: SpeechStats = SpeechStats(
            chunkCount = 0,
            resplitCount = 0,
            clampedCount = 0,
            invalidCount = 0,
            totalDuration = 0.0,
            avgChunkDuration = 0.0,
        )

        /**
         * 由累加器装快照；均值在块数为零时交归零口径，堵住除零异常。
         * 为什么均值在这里算而不是在累加器里实时维护：计数随时在变，实时均值会在
         * 两次快照之间漂移；快照时刻一次性算出，口径可复现。
         */
        fun snapshot(
            chunkCount: Int,
            resplitCount: Int,
            clampedCount: Int,
            invalidCount: Int,
            totalDuration: Double,
        ): SpeechStats {
            val avg = if (chunkCount > 0) totalDuration / chunkCount else 0.0
            return SpeechStats(
                chunkCount = chunkCount,
                resplitCount = resplitCount,
                clampedCount = clampedCount,
                invalidCount = invalidCount,
                totalDuration = totalDuration,
                avgChunkDuration = avg,
            )
        }
    }
}

/**
 * 朗读统计累加器：只增不改，与纯数据快照分开。
 *
 * 为什么累加器独立成类：快照是只读值对象，不能边分块边写；把可变计数收进 recorder，
 * 上层装配时只持有 recorder，读统计时取一份不可变快照，避免快照被后续分块污染。
 */
class SpeechStatsRecorder {

    private var chunks = 0
    private var resplit = 0
    private var clamped = 0
    private var invalid = 0
    private var totalDuration = 0.0

    /** 记一批有效分块结果；块时长逐块累加，二次切句条数按结果留痕。 */
    fun addBuilt(outcome: ChunkOutcome.Built, clampedMarks: Int = 0) {
        chunks += outcome.chunks.size
        resplit += outcome.resplitCount
        clamped += clampedMarks
        totalDuration += outcome.chunks.sumOf { it.duration }
    }

    /** 记一条被收口的朗读标记；不并入块数与时长。 */
    fun addClampedMark() {
        clamped += 1
    }

    /** 记一批非法参数 Invalid；不并入块数与时长。 */
    fun addInvalid() {
        invalid += 1
    }

    /** 复制当前计数为只读快照。 */
    fun snapshot(): SpeechStats = SpeechStats.snapshot(
        chunkCount = chunks,
        resplitCount = resplit,
        clampedCount = clamped,
        invalidCount = invalid,
        totalDuration = totalDuration,
    )
}
