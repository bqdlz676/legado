package io.legado.app.core.text.layout.notefall

/**
 * 注文降级统计只读快照。
 *
 * 〔口径〕
 * - [byTier] 四档各自落位次数，按枚举序排定；[droppedNoteCount] 即 DROP 档落位数。
 * - 各标记次数：[invalidCount] 无效口径、[assumedCount] 兜底猜档、[emptyCount] 空注、
 *   [acceptedCount] 可争取档接住、[rejectedCount] 被拒档记录条数、[droppedCount] 末档兜底次数、
 *   [skippedCount] 规格跳过档条数、[overflowedCount] 预算溢出推章末次数。
 * - [avgDegradeRungs] 平均降级档数 = 落位档序和 / 注数（INLINE 0、FOOT 1、ENDNOTE 2、DROP 3）。
 * - [maxGap] 历次被拒档中最大缺口；无被拒记 0。快照与记账同源，导出后不得就地改计数。
 */
data class NoteFallStatsSnapshot(
    val noteCount: Int,
    val byTier: Map<Tier, Int>,
    val invalidCount: Int,
    val assumedCount: Int,
    val emptyCount: Int,
    val acceptedCount: Int,
    val rejectedCount: Int,
    val droppedCount: Int,
    val skippedCount: Int,
    val overflowedCount: Int,
    val avgDegradeRungs: Double,
    val maxGap: Double,
    val droppedNoteCount: Int,
)

/**
 * 降级阶梯与页脚预算的集中记账器。
 *
 * 为什么统计与裁决分离：阶梯裁决、预算分配、档位解析三处各有入口，分散自报会让口径漂移；
 * 单一计数器集中收口，对外只暴露只读快照，调试与回执不得就地改计数。
 */
class NoteFallStats {

    private var _noteCount = 0
    private val _byTier = mutableMapOf<Tier, Int>()
    private var _invalidCount = 0
    private var _assumedCount = 0
    private var _emptyCount = 0
    private var _acceptedCount = 0
    private var _rejectedCount = 0
    private var _droppedCount = 0
    private var _skippedCount = 0
    private var _overflowedCount = 0
    private var _rungsSum = 0
    private var _maxGap = 0.0

    /** 记一条阶梯裁决回执：落位档、标记、被拒 / 跳过条数、缺口与降级档数。 */
    fun record(fall: FallResult) {
        _noteCount += 1
        _byTier[fall.tier] = _byTier.getOrDefault(fall.tier, 0) + 1
        if (fall.invalid) _invalidCount += 1
        if (fall.empty) _emptyCount += 1
        if (fall.accepted) _acceptedCount += 1
        if (fall.dropped) _droppedCount += 1
        _rejectedCount += fall.rejected.size
        _skippedCount += fall.skipped.size
        _rungsSum += Tier.order(fall.tier)
        fall.rejected.forEach { entry ->
            if (entry.gap > _maxGap) _maxGap = entry.gap
        }
    }

    /** 记一条预算分配回执：落位档、溢出与无效标记。 */
    fun record(budgeted: BudgetedNote) {
        _noteCount += 1
        _byTier[budgeted.tier] = _byTier.getOrDefault(budgeted.tier, 0) + 1
        if (budgeted.invalid) _invalidCount += 1
        if (budgeted.overflowed) _overflowedCount += 1
        _rungsSum += Tier.order(budgeted.tier)
    }

    /** 记一条档位解析回执：兜底猜档与无效标记。 */
    fun record(resolved: ResolvedTier) {
        if (resolved.assumed) _assumedCount += 1
        if (resolved.invalid) _invalidCount += 1
    }

    /** 只读快照；注数为 0 时平均降级档数记 0，不做除零。 */
    fun snapshot(): NoteFallStatsSnapshot {
        val orderedByTier = Tier.values().associateWith { _byTier.getOrDefault(it, 0) }
        val avg = if (_noteCount == 0) 0.0 else _rungsSum.toDouble() / _noteCount
        return NoteFallStatsSnapshot(
            noteCount = _noteCount,
            byTier = orderedByTier,
            invalidCount = _invalidCount,
            assumedCount = _assumedCount,
            emptyCount = _emptyCount,
            acceptedCount = _acceptedCount,
            rejectedCount = _rejectedCount,
            droppedCount = _droppedCount,
            skippedCount = _skippedCount,
            overflowedCount = _overflowedCount,
            avgDegradeRungs = avg,
            maxGap = _maxGap,
            droppedNoteCount = orderedByTier.getValue(Tier.DROP),
        )
    }
}
