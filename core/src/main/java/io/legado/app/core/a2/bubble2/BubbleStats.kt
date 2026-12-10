package io.legado.app.core.a2.bubble2

/**
 * 气泡画像只读快照：定位次数、clamped/invalid 计数、平均尾长。
 *
 * 不可变一帧：计数在装配点就地递增，直接暴露可变字段会让上层读到半更新状态。
 *
 * @param placements 定位事件总数（含夹紧件，作分母对账）
 * @param clamped 理想位置越界被夹紧回视口的次数
 * @param invalidTails 尾角长度非法（≤0）的条数
 * @param averageTailLength 合法尾角的平均长度；无合法尾角记 0 不除零
 */
data class BubbleStats(
    val placements: Long,
    val clamped: Long,
    val invalidTails: Long,
    val averageTailLength: Double,
) {

    companion object {
        /** 空基线：计数归零、均值记 0，避免下游对 null 快照拆字段。 */
        val Empty: BubbleStats = BubbleStats(0, 0, 0, 0.0)
    }
}

/**
 * 气泡画像累加器：定位结果与尾角结果各记一笔，[snapshot] 冻结一帧对账。
 * 均值分母只取合法尾角；非法尾角只计数、不摊进平均长度，避免默认长度拉低口径。
 */
class BubbleStatsRecorder {

    private var placements = 0L
    private var clamped = 0L
    private var invalidTails = 0L
    private val validTailLengths = mutableListOf<Double>()

    /** 记一次定位：先记定位总数，夹紧件再入 clamped 账。 */
    fun record(placement: BalloonPlacement) {
        placements++
        if (placement.clamped) clamped++
    }

    /** 记一枚尾角：非法件入 invalid 账，合法件长度留待摊平均。 */
    fun record(tail: Tail) {
        if (tail.invalid) {
            invalidTails++
        } else {
            validTailLengths += tail.length
        }
    }

    /** 取当前计数只读快照；平均长度在快照侧派生，不挂账避免双写漂移。 */
    fun snapshot(): BubbleStats {
        val averageTailLength = if (validTailLengths.isEmpty()) {
            0.0
        } else {
            validTailLengths.average()
        }
        return BubbleStats(
            placements = placements,
            clamped = clamped,
            invalidTails = invalidTails,
            averageTailLength = averageTailLength,
        )
    }
}
