package io.legado.app.core.text.layout.rhythm

/**
 * 节奏统计只读快照：各档页数、注图收紧次数、平滑拉平次数、全章最大跳变量。
 *
 * 〔口径〕[pageCount] 按档位枚举序排定；[tightenedCount] 只记裁决回执中标收紧者，持平不计数；
 * [smoothedCount] 记平滑趟被插值段数；[maxJump] 取录入跳变量最大值，无录入记 0.0。
 */
data class RhythmStatsSnapshot(
    val pageCount: Map<Breathing, Int>,
    val tightenedCount: Int,
    val smoothedCount: Int,
    val maxJump: Double,
)

/**
 * 节奏记账：裁决回执与平滑标记两处分别录入，集中收口，对外只出只读快照。
 *
 * 为什么统计与裁决分离：逐页定档、整章平滑、回执导出三处各有入口，分散自报会让口径漂移；
 * 单一计数器收口后，调试与回放不得就地改计数。
 */
class RhythmStats {

    private val _pageCount = mutableMapOf<Breathing, Int>()
    private var _tightened = 0
    private var _smoothed = 0
    private var _maxJump = 0.0

    /** 记录一页裁决：所在档页数 +1，标收紧则收紧次数 +1。 */
    fun record(decision: RhythmDecision) {
        _pageCount[decision.breathing] = _pageCount.getOrDefault(decision.breathing, 0) + 1
        if (decision.tightened) _tightened += 1
    }

    /** 记录一段平滑结果：被插值则平滑次数 +1，跳变量并入最大值。 */
    fun recordSmooth(smoothed: Boolean, jump: Double) {
        if (smoothed) _smoothed += 1
        if (jump > _maxJump) _maxJump = jump
    }

    /** 只读快照，各档页数按枚举序排定。 */
    fun snapshot(): RhythmStatsSnapshot {
        val ordered = Breathing.values().associateWith { _pageCount.getOrDefault(it, 0) }
        return RhythmStatsSnapshot(
            pageCount = ordered,
            tightenedCount = _tightened,
            smoothedCount = _smoothed,
            maxJump = _maxJump,
        )
    }
}
