package io.legado.app.core.text.layout.budget

/**
 * 预算运行统计只读快照。
 *
 * 〔口径〕[dwell] 为各档停留样本数（按档位枚举序固定）；[degradeCount]/[raiseCount] 只记档位
 * 实际发生移动的裁决，持平不计数；[clampedCount] 为脏耗时被钳 0 的样本数。快照与记账同源，
 * 导出后不得就地改计数。
 */
data class BudgetStatsSnapshot(
    val sampleCount: Int,
    val clampedCount: Int,
    val degradeCount: Int,
    val raiseCount: Int,
    val dwell: Map<Tier, Int>,
)

/**
 * 耗时预算统计记账。
 *
 * 为什么统计与裁决分离：样本采集、档位裁决、开关消费三处各有入口，分散自报会让口径漂移；
 * 单一计数器集中收口，对外只暴露只读快照，调试与回执不得就地改计数。
 */
class BudgetStats {

    private var _sampleCount = 0
    private var _clampedCount = 0
    private var _degradeCount = 0
    private var _raiseCount = 0
    private val _dwell = mutableMapOf<Tier, Int>()

    /** 样本总数。 */
    val sampleCount: Int get() = _sampleCount

    /** 被钳 0 的脏样本数。 */
    val clampedCount: Int get() = _clampedCount

    /** 累计降档次数。 */
    val degradeCount: Int get() = _degradeCount

    /** 累计回升次数。 */
    val raiseCount: Int get() = _raiseCount

    /** 记录一页样本：样本数 +1，脏样本 +1，样本所在档停留计数 +1。 */
    fun record(sample: LatencySample) {
        _sampleCount += 1
        if (sample.clamped) _clampedCount += 1
        _dwell[sample.tier] = _dwell.getOrDefault(sample.tier, 0) + 1
    }

    /** 记录一次档位裁决：按档位序差判定降 / 升 / 持平，持平不计数。 */
    fun recordDecision(from: Tier, to: Tier) {
        when {
            to.ordinal > from.ordinal -> _degradeCount += 1
            to.ordinal < from.ordinal -> _raiseCount += 1
            else -> Unit
        }
    }

    /** 某档停留样本数；未停留过返回 0。 */
    fun dwellCount(tier: Tier): Int = _dwell.getOrDefault(tier, 0)

    /** 只读快照，dwell 按档位枚举序排定。 */
    fun snapshot(): BudgetStatsSnapshot {
        val orderedDwell = Tier.values().associateWith { _dwell.getOrDefault(it, 0) }
        return BudgetStatsSnapshot(
            sampleCount = _sampleCount,
            clampedCount = _clampedCount,
            degradeCount = _degradeCount,
            raiseCount = _raiseCount,
            dwell = orderedDwell,
        )
    }
}
