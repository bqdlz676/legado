package io.legado.app.core.a2.epoch2

/**
 * 纪元换算画像只读快照：JDN 正算 / 反解 / 纪元秒计数 + 三态分桶计数。
 *
 * 为什么用不可变快照：换算链路可能被上层反复调用，直接暴露可变字段会让下游读到半更新
 * 状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param forwardCount 年月日 → JDN 正算次数
 * @param reverseCount JDN → 年月日反解次数
 * @param unixCount 纪元秒换算次数
 * @param assumedCount 推定态条数（切换点前的格里历外推）
 * @param clampedCount 钳制态条数（日序号钳回当月末日）
 * @param invalidCount 非法态条数（年月越界、日序小于 1、时分秒越界）
 */
data class EpochStats2(
    val rounds: Int,
    val forwardCount: Int,
    val reverseCount: Int,
    val unixCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: EpochStats2 = EpochStats2(0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；历法判定 / JDN 与纪元秒换算归 [EpochKernel2]。
 */
class EpochStats2Recorder {

    private var rounds = 0
    private var forward = 0
    private var reverse = 0
    private var unix = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: EpochMark2) {
        when (mark) {
            EpochMark2.ASSUMED -> assumed++
            EpochMark2.CLAMPED -> clamped++
            EpochMark2.INVALID -> invalid++
            EpochMark2.PLAIN -> Unit
        }
    }

    /** 上报一次年月日 → JDN 正算。 */
    fun recordForward(stamp: JdnStamp2) {
        rounds++
        forward++
        bump(stamp.date.mark)
    }

    /** 上报一次 JDN → 年月日反解。 */
    fun recordReverse(date: DateYmd2) {
        rounds++
        reverse++
        bump(date.mark)
    }

    /** 上报一次纪元秒换算。 */
    fun recordUnix(stamp: EpochStamp2) {
        rounds++
        unix++
        bump(stamp.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): EpochStats2 =
        EpochStats2(
            rounds = rounds,
            forwardCount = forward,
            reverseCount = reverse,
            unixCount = unix,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
