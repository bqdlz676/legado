package io.legado.app.core.host.ringbreakblank

// 统计件：data class 承载兜底累计口径，snapshot() 出快照；companion 给 Empty 初始值。

/** 兜底统计快照：正常件数与六种情形各一件计数、最近情形键。 */
data class BlankStats(
    val readyCount: Int,
    val emptyCount: Int,
    val zeroHeightCount: Int,
    val negativeCount: Int,
    val nanCount: Int,
    val oversizeCount: Int,
    val tinyCount: Int,
    val lastCaseKey: String?,
) {
    /** 出当前快照：字段即口径本身，不再二次加工，保证可逐字回算。 */
    fun snapshot(): BlankStats = this

    companion object {
        /** 空态统计：全零、情形键为空，作为累计起点。 */
        val Empty: BlankStats = BlankStats(
            readyCount = 0,
            emptyCount = 0,
            zeroHeightCount = 0,
            negativeCount = 0,
            nanCount = 0,
            oversizeCount = 0,
            tinyCount = 0,
            lastCaseKey = null,
        )
    }
}

/** 统计累计器：逐条记录兜底结果，按情形键落位；未知键不计入任何档位。 */
class BlankStatsAccumulator(private var stats: BlankStats = BlankStats.Empty) {

    /** 记录一条兜底结果：按安全记录的情形键分发到对应计数档。 */
    fun record(result: BlankResult): BlankStats {
        val record = when (result) {
            is BlankResult.Ready -> result.record
            is BlankResult.Degraded -> result.record
            is BlankResult.Empty -> result.record
            is BlankResult.Failed -> result.record
        }
        stats = when (record.caseKey) {
            "B-OK" -> stats.copy(
                readyCount = stats.readyCount + 1,
                lastCaseKey = record.caseKey,
            )
            BlankCase.EMPTY_BASKET.key -> stats.copy(
                emptyCount = stats.emptyCount + 1,
                lastCaseKey = record.caseKey,
            )
            BlankCase.ZERO_HEIGHT.key -> stats.copy(
                zeroHeightCount = stats.zeroHeightCount + 1,
                lastCaseKey = record.caseKey,
            )
            BlankCase.NEGATIVE_DIAMETER.key -> stats.copy(
                negativeCount = stats.negativeCount + 1,
                lastCaseKey = record.caseKey,
            )
            BlankCase.ALL_NAN.key -> stats.copy(
                nanCount = stats.nanCount + 1,
                lastCaseKey = record.caseKey,
            )
            BlankCase.OVERSIZE.key -> stats.copy(
                oversizeCount = stats.oversizeCount + 1,
                lastCaseKey = record.caseKey,
            )
            BlankCase.TINY.key -> stats.copy(
                tinyCount = stats.tinyCount + 1,
                lastCaseKey = record.caseKey,
            )
            else -> stats.copy(lastCaseKey = record.caseKey)
        }
        return stats
    }

    /** 批量记录：逐条复用 record，保持单条口径一致。 */
    fun recordAll(results: List<BlankResult>): BlankStats {
        results.forEach { record(it) }
        return stats
    }

    /** 取当前快照。 */
    fun snapshot(): BlankStats = stats.snapshot()

    /** 复位到 Empty；便于一轮批次结束后重新累计。 */
    fun reset(): BlankStats {
        stats = BlankStats.Empty
        return stats
    }

    /** 兜底恢复件数：除正常外的五种降级与空态合计。 */
    fun recoveredCount(): Int =
        stats.emptyCount + stats.zeroHeightCount + stats.negativeCount +
            stats.nanCount + stats.oversizeCount + stats.tinyCount

    /** 正常率：Ready 占累计总数比例；无记录时记 0，分母先判零避免除零。 */
    fun readyRatio(): Double {
        val total = stats.readyCount + recoveredCount()
        return if (total == 0) 0.0 else stats.readyCount.toDouble() / total
    }
}
