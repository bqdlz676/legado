package io.legado.app.core.a2.bitset2

/**
 * bitset2 统计画像只读快照。
 *
 * 为什么用不可变快照：位集链路可能被上层反复调用，直接暴露可变字段会让下游读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param setCount 置位 / 清位上报次数
 * @param opCount 交并差运算次数
 * @param rankCount 前缀计数查询次数
 * @param selectCount 第 k 置位查询次数
 * @param densityCount 形态推定次数
 * @param assumedCount 推定态次数（空集密度占位）
 * @param clampedCount 钳制态次数（rank 越界 / 阈值越界）
 * @param invalidCount 非法态次数（负下标 / select 越位次）
 */
data class Bitset2Stats2(
    val rounds: Long,
    val setCount: Long,
    val opCount: Long,
    val rankCount: Long,
    val selectCount: Long,
    val densityCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Bitset2Stats2 = Bitset2Stats2(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；位运算与形态推定归 [SegBitSet2]。
 */
class Bitset2Stats2Recorder {

    private var rounds = 0L
    private var setCount = 0L
    private var opCount = 0L
    private var rankCount = 0L
    private var selectCount = 0L
    private var densityCount = 0L
    private var assumed = 0L
    private var clamped = 0L
    private var invalid = 0L

    private fun bump(mark: BitMark2) {
        when (mark) {
            BitMark2.ASSUMED -> assumed++
            BitMark2.CLAMPED -> clamped++
            BitMark2.INVALID -> invalid++
            BitMark2.PLAIN -> Unit
        }
    }

    /** 上报一次置位 / 清位回执。 */
    fun recordSet(mark: BitMark2) {
        rounds++
        setCount++
        bump(mark)
    }

    /** 上报一次交并差运算回执。 */
    fun recordOp(op: BitOp2) {
        rounds++
        opCount++
        bump(op.mark)
    }

    /** 上报一次前缀计数回执。 */
    fun recordRank(rank: Rank2) {
        rounds++
        rankCount++
        bump(rank.mark)
    }

    /** 上报一次 select 回执。 */
    fun recordSelect(select: Select2) {
        rounds++
        selectCount++
        bump(select.mark)
    }

    /** 上报一次形态推定回执。 */
    fun recordDensity(density: Density2) {
        rounds++
        densityCount++
        bump(density.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Bitset2Stats2 =
        Bitset2Stats2(
            rounds = rounds,
            setCount = setCount,
            opCount = opCount,
            rankCount = rankCount,
            selectCount = selectCount,
            densityCount = densityCount,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
