package io.legado.app.core.host.heelwear

/**
 * 六种兜底统计快照：累计解析轮次、正常件与六类兜底各自命中次数。
 * 占比派生值分母先判零，空态返 0.0，不除零。
 */
data class HeelWearStats(
    val resolvedCount: Int,
    val normalCount: Int,
    val emptyBoardCount: Int,
    val zeroToothCount: Int,
    val negativeLengthCount: Int,
    val allNanCount: Int,
    val oversizeCount: Int,
    val tinyCount: Int
) {
    /** 兜底命中率：分母为解析总轮次；零轮次返 0.0。 */
    val fallbackRatio: Double
        get() = if (resolvedCount == 0) 0.0 else (resolvedCount - normalCount).toDouble() / resolvedCount

    /** 正常件占比：与 fallbackRatio 互补，分母先判零。 */
    val normalRatio: Double
        get() = if (resolvedCount == 0) 0.0 else normalCount.toDouble() / resolvedCount

    /** 某类命中占解析总数比：分母为解析总轮次；空态返 0.0，不除零。 */
    fun kindRatio(kind: BlankKind): Double {
        if (resolvedCount == 0) return 0.0
        return countOf(kind).toDouble() / resolvedCount
    }

    /** 异常兜底总命中：解析总数扣正常件，供一眼看兜底压力。 */
    val fallbackKindCount: Int
        get() = resolvedCount - normalCount

    /** 按类别取命中次数：未列类别返 0，不抛越界。 */
    fun countOf(kind: BlankKind): Int = when (kind) {
        BlankKind.EMPTY_BOARD -> emptyBoardCount
        BlankKind.ZERO_TOOTH -> zeroToothCount
        BlankKind.NEGATIVE_LENGTH -> negativeLengthCount
        BlankKind.ALL_NAN -> allNanCount
        BlankKind.OVERSIZE -> oversizeCount
        BlankKind.TINY -> tinyCount
        BlankKind.NORMAL -> normalCount
    }

    /** 记录仪：逐条吃兜底回执，按类别挂账；安全值不重复累加。 */
    class Recorder {
        private var resolvedCount = 0
        private var normalCount = 0
        private var emptyBoardCount = 0
        private var zeroToothCount = 0
        private var negativeLengthCount = 0
        private var allNanCount = 0
        private var oversizeCount = 0
        private var tinyCount = 0

        /** 记一条兜底回执；类别互斥，每条只进一个计数槽。 */
        fun record(outcome: BlankOutcome) {
            resolvedCount += 1
            when (outcome.kind) {
                BlankKind.NORMAL -> normalCount += 1
                BlankKind.EMPTY_BOARD -> emptyBoardCount += 1
                BlankKind.ZERO_TOOTH -> zeroToothCount += 1
                BlankKind.NEGATIVE_LENGTH -> negativeLengthCount += 1
                BlankKind.ALL_NAN -> allNanCount += 1
                BlankKind.OVERSIZE -> oversizeCount += 1
                BlankKind.TINY -> tinyCount += 1
            }
        }

        /** 出只读快照：内部计数不外泄。 */
        fun snapshot(): HeelWearStats {
            return HeelWearStats(
                resolvedCount = resolvedCount,
                normalCount = normalCount,
                emptyBoardCount = emptyBoardCount,
                zeroToothCount = zeroToothCount,
                negativeLengthCount = negativeLengthCount,
                allNanCount = allNanCount,
                oversizeCount = oversizeCount,
                tinyCount = tinyCount
            )
        }
    }

    companion object {
        /** 空基线：未解析时的归零快照，供初始态与空态对照。 */
        val Empty = HeelWearStats(0, 0, 0, 0, 0, 0, 0, 0)
    }
}
