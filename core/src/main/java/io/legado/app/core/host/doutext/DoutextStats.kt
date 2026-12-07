package io.legado.app.core.host.doutext

/**
 * 断句统计只读快照（为什么独立：观测量与结果对象分离，观测改动不动计算；
 * 适用条件：每次 [DoutextHost.split] 调一次 [of]，状态名只从 [stateOf] 取）。
 *
 * 口径：readyCount 正常断句；degradedCount 超句数上限；emptyCount 无可断内容；
 * failedCount 入参非法；sentenceTotal 累计句数；charTotal 累计字符数。
 */
data class DoutextStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val sentenceTotal: Int = 0,
    val charTotal: Int = 0
) {
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    /** 平均句长（字符/句），无句时给 0，避免除零。 */
    val avgLength: Int
        get() = if (sentenceTotal == 0) 0 else charTotal / sentenceTotal

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: DoutextResult): String = when (result) {
            is DoutextResult.Ready -> STATE_READY
            is DoutextResult.Degraded -> STATE_DEGRADED
            is DoutextResult.Empty -> STATE_EMPTY
            is DoutextResult.Failed -> STATE_FAILED
        }

        fun of(result: DoutextResult): DoutextStats = when (result) {
            is DoutextResult.Ready -> DoutextStats(
                readyCount = 1,
                sentenceTotal = result.sentences.size,
                charTotal = result.charCount
            )

            is DoutextResult.Degraded -> DoutextStats(
                degradedCount = 1,
                sentenceTotal = result.sentences.size
            )

            is DoutextResult.Empty -> DoutextStats(emptyCount = 1)
            is DoutextResult.Failed -> DoutextStats(failedCount = 1)
        }

        fun merge(a: DoutextStats, b: DoutextStats): DoutextStats = DoutextStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
            sentenceTotal = a.sentenceTotal + b.sentenceTotal,
            charTotal = a.charTotal + b.charTotal
        )
    }
}
