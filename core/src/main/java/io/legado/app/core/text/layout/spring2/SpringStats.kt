package io.legado.app.core.text.layout.spring2

/**
 * 弹簧动画统计只读快照（不可变）。[Empty] 为全零基线，无样本时平均量记 0、不除零。
 *
 * @property underdampedCount / criticalCount / overdampedCount 三态各自次数。
 * @property overshootCount 越过终点 5% 以上的次数。
 * @property timedOutCount 兜底超时未落定的次数。
 * @property clampedCount 阻尼比或时刻越界被钳回的次数。
 * @property invalidCount 刚度 / 质量非法回落默认参数的次数。
 * @property avgSettleDurationSec 平均稳定时长秒；无样本记 0.0。
 */
data class SpringStatsSnapshot(
    val underdampedCount: Int,
    val criticalCount: Int,
    val overdampedCount: Int,
    val overshootCount: Int,
    val timedOutCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val avgSettleDurationSec: Double,
) {
    companion object {
        /** 全零基线：新建记账前的空口径。 */
        val Empty: SpringStatsSnapshot = SpringStatsSnapshot(0, 0, 0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 弹簧统计记账。
 *
 * 为什么统计与裁决分离：采样、稳定、参数三条入口各自留痕会让口径漂移；
 * 单一计数器集中收口，对外只暴露只读快照，调试与回执不得就地改计数。
 */
class SpringStats {

    private var under = 0
    private var critical = 0
    private var over = 0
    private var overshoot = 0
    private var timedOut = 0
    private var clamped = 0
    private var invalid = 0
    private var settleSum = 0.0
    private var settleSamples = 0

    /** 记一条样本：分类型计数 + 标记留痕 + 累计稳定时长。 */
    fun record(spring: Spring, settle: SettleResult, sample: SampleResult) {
        // 参数非法（已回落默认参数）的样本不计入三态档位与各类标记，只进 invalid 计数；
        // 其退化响应不参与过冲 / 超时 / 钳制留痕，也不进稳定时长均值口径。
        if (spring.invalid) {
            invalid += 1
            return
        }
        when (spring.regime) {
            SpringRegime.UNDERDAMPED -> under += 1
            SpringRegime.CRITICAL -> critical += 1
            SpringRegime.OVERDAMPED -> over += 1
        }
        if (settle.overshoot) overshoot += 1
        if (settle.timedOut) timedOut += 1
        if (sample.clamped) clamped += 1
        settleSum += settle.settleTime
        settleSamples += 1
    }

    /** 只读快照；平均时长在无样本时记 0，不除零。 */
    fun snapshot(): SpringStatsSnapshot = SpringStatsSnapshot(
        underdampedCount = under,
        criticalCount = critical,
        overdampedCount = over,
        overshootCount = overshoot,
        timedOutCount = timedOut,
        clampedCount = clamped,
        invalidCount = invalid,
        avgSettleDurationSec = if (settleSamples == 0) 0.0 else settleSum / settleSamples,
    )
}
