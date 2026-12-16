package io.legado.app.core.text.layout.ladder2

/**
 * 多级标题阶梯运行统计：层数、各类标记次数、最大层级、平均题前间距、被推下页标题数；
 * 对外只暴露只读快照。
 *
 * 〔记账口径〕Level / Ladder / Jump / Keep 四类判定分散在四个件里，集中由本件收口，
 * 避免各模块自报口径漂移；快照各口径逐项与本类计数对齐。
 */
class LadderStats {

    private var _levelCount = 0
    private var _invalid = 0
    private var _assumed = 0
    private var _clamped = 0
    private var _forced = 0
    private var _inverted = 0
    private var _tooSmall = 0
    private var _skipped = 0
    private var _empty = 0
    private var _pushNext = 0
    private var _freshPage = 0
    private var _noKeep = 0
    private var _maxDepth = 0
    private var _gapTotal = 0
    private var _gapCount = 0
    private var _pushed = 0

    /** 记一条原始标题参数：入账层数、坏输入标记、最大层级与题前间距。 */
    fun recordLevel(level: Level) {
        _levelCount += 1
        if (level.invalid) _invalid += 1
        if (level.assumed) _assumed += 1
        if (level.clamped) _clamped += 1
        _maxDepth = maxOf(_maxDepth, level.depth)
        _gapTotal += level.gapBeforeLines
        _gapCount += 1
    }

    /** 记一份阶梯裁决回执：入账 forced / inverted / tooSmall 次数与最大层级。 */
    fun recordLadder(ladder: Ladder) {
        _forced += ladder.forcedCount
        _inverted += ladder.invertedCount
        _tooSmall += ladder.tooSmallCount
        ladder.rungs.forEach { rung ->
            _maxDepth = maxOf(_maxDepth, rung.depth)
        }
    }

    /** 记一份检级跳回执：入账跳级次数与空序列次数。 */
    fun recordJump(jump: JumpReport) {
        _skipped += jump.skips.size
        if (jump.empty) _empty += 1
    }

    /** 记一份挂底判定：入账标记次数；pushNext 同时累入被推下页标题数。 */
    fun recordKeep(decision: KeepDecision) {
        when (decision.tag) {
            KeepTag.PUSH_NEXT -> {
                _pushNext += 1
                _pushed += 1
            }
            KeepTag.FRESH_PAGE -> _freshPage += 1
            KeepTag.NO_KEEP -> _noKeep += 1
            KeepTag.KEPT -> Unit
        }
    }

    /** 只读快照，供回执 / 调试导出。 */
    fun snapshot(): LadderStatsSnapshot = LadderStatsSnapshot(
        levelCount = _levelCount,
        invalidCount = _invalid,
        assumedCount = _assumed,
        clampedCount = _clamped,
        forcedCount = _forced,
        invertedCount = _inverted,
        tooSmallCount = _tooSmall,
        skippedCount = _skipped,
        emptyCount = _empty,
        pushNextCount = _pushNext,
        freshPageCount = _freshPage,
        noKeepCount = _noKeep,
        maxDepth = _maxDepth,
        avgGapBeforeLines = if (_gapCount == 0) 0.0 else _gapTotal.toDouble() / _gapCount,
        pushedCount = _pushed,
    )
}

/**
 * 只读统计快照：十五组口径与 [LadderStats] 一一对应。
 *
 * @property levelCount 入账标题条数。
 * @property invalidCount depth / sizeScale 越界次数。
 * @property assumedCount 默认值顶替坏字段次数。
 * @property clampedCount 题前间距或剩余行数负值被钳次数。
 * @property forcedCount 倒挂被强制下一档次数。
 * @property invertedCount 间距倒挂并交换对数。
 * @property tooSmallCount 末档跌破下限被抬高次数。
 * @property skippedCount 跳级处数。
 * @property emptyCount 空序列次数。
 * @property pushNextCount 余量不足被推下页次数。
 * @property freshPageCount 自新页起次数。
 * @property noKeepCount 明确允许挂底次数。
 * @property maxDepth 出现过的最大层级。
 * @property avgGapBeforeLines 入账标题平均题前空行；无入账为 0。
 * @property pushedCount 被推下页标题数（pushNext 口径）。
 */
data class LadderStatsSnapshot(
    val levelCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val forcedCount: Int,
    val invertedCount: Int,
    val tooSmallCount: Int,
    val skippedCount: Int,
    val emptyCount: Int,
    val pushNextCount: Int,
    val freshPageCount: Int,
    val noKeepCount: Int,
    val maxDepth: Int,
    val avgGapBeforeLines: Double,
    val pushedCount: Int,
)
