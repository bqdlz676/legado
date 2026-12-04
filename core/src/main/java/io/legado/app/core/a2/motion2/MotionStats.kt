package io.legado.app.core.a2.motion2

/**
 * 动效采样只读统计快照：采样结束后任何操作都不改这份数值。
 *
 * @param sampleCount 采样点总数
 * @param linearCount 线性曲线采样点数
 * @param easeOutCount 先快后慢曲线采样点数
 * @param easeInCount 先慢后快曲线采样点数
 * @param backCount 回弹曲线采样点数
 * @param overshootCount 输出越过 0..1 的采样点数
 * @param clampedCount 进度被钳制的求值次数
 * @param assumedCount 未知型回退线性的求值次数
 * @param invalidCount 采样点数非法被判 Invalid 的批次数
 */
data class MotionStats(
    val sampleCount: Int,
    val linearCount: Int,
    val easeOutCount: Int,
    val easeInCount: Int,
    val backCount: Int,
    val overshootCount: Int,
    val clampedCount: Int,
    val assumedCount: Int,
    val invalidCount: Int,
) {

    companion object {

        /** 空动效归零快照：所有计数为 0。
         *  为什么显式造一份而不是留空引用：上层展示统计时不必再判空，空集口径唯一。 */
        val Empty: MotionStats = MotionStats(
            sampleCount = 0,
            linearCount = 0,
            easeOutCount = 0,
            easeInCount = 0,
            backCount = 0,
            overshootCount = 0,
            clampedCount = 0,
            assumedCount = 0,
            invalidCount = 0,
        )

        /** 由累加器装快照。 */
        fun snapshot(
            sampleCount: Int,
            linearCount: Int,
            easeOutCount: Int,
            easeInCount: Int,
            backCount: Int,
            overshootCount: Int,
            clampedCount: Int,
            assumedCount: Int,
            invalidCount: Int,
        ): MotionStats = MotionStats(
            sampleCount = sampleCount,
            linearCount = linearCount,
            easeOutCount = easeOutCount,
            easeInCount = easeInCount,
            backCount = backCount,
            overshootCount = overshootCount,
            clampedCount = clampedCount,
            assumedCount = assumedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 动效统计累加器：只增不改，与纯数据快照分开。
 *
 * 为什么各型点数在采样批次上累计而不是逐点记类型：批次入口已知曲线型，整批点数
 * 一次性入账，避免逐点重复分支判断；求值阶段的钳制与兜底标记走独立入口，与布点
 * 口径分开。
 */
class MotionStatsRecorder {

    private var samples = 0
    private var linear = 0
    private var easeOut = 0
    private var easeIn = 0
    private var back = 0
    private var overshoot = 0
    private var clamped = 0
    private var assumed = 0
    private var invalid = 0

    /** 记一批有效采样；点数按曲线型归口，越界点数随结果留痕。 */
    fun addSampled(sampled: SampleOutcome.Sampled, type: EaseType) {
        val count = sampled.points.size
        samples += count
        when (type) {
            EaseType.LINEAR -> linear += count
            EaseType.EASE_OUT -> easeOut += count
            EaseType.EASE_IN -> easeIn += count
            EaseType.BACK -> back += count
        }
        overshoot += sampled.overshootCount
    }

    /** 记一次单进度求值；钳制与兜底标记分别留痕。 */
    fun addEvaluation(evaluation: EaseEvaluation) {
        if (evaluation.clamped) clamped += 1
        if (evaluation.assumed) assumed += 1
    }

    /** 直接记一条非法采样批次；不并入点数与越界计数。 */
    fun addInvalid() {
        invalid += 1
    }

    /** 复制当前计数为只读快照。 */
    fun snapshot(): MotionStats = MotionStats.snapshot(
        sampleCount = samples,
        linearCount = linear,
        easeOutCount = easeOut,
        easeInCount = easeIn,
        backCount = back,
        overshootCount = overshoot,
        clampedCount = clamped,
        assumedCount = assumed,
        invalidCount = invalid,
    )
}
