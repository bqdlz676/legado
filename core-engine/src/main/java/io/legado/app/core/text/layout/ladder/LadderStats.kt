package io.legado.app.core.text.layout.ladder

/**
 * 标题阶梯链路运行统计：各档标题数、七类坏标记次数、最小档字号差、装饰总高。
 *
 * 〔记账口径〕计数与实现分离：档位钳制、规格阶梯、跳级补位、整块挪页四类标记分散在
 * 三个判定件里，集中由本件收口，避免各模块自报口径漂移；对外只暴露只读快照。
 */
class LadderStats {

    private val _byLevel: MutableMap<HeadingLevel, Int> = mutableMapOf()
    private var _invalid = 0
    private var _clamped = 0
    private var _indistinct = 0
    private var _filled = 0
    private var _jumped = 0
    private var _moved = 0
    private var _oversize = 0
    private var _minTierGapPx: Float? = null
    private var _totalDecorHeightPx = 0f

    /**
     * 记一条标题：连带其解析、阶梯规格、跳级补位、整块判定结果一并入账。
     *
     * @param level 本标题落定档，各档标题数按它累计。
     * @param resolution 档位解析回执；invalid / clamped 标记入账。
     * @param spec 阶梯规格；indistinct 标记与最小档字号差入账。
     * @param skip 跳级补位回执；filled 占位数与 jumped 标记入账。
     * @param decision 整块判定回执；moved / oversize 标记入账。
     * @param decorHeightPx 本条装饰块高（px），累入装饰总高。
     */
    fun record(
        level: HeadingLevel,
        resolution: LevelResolution? = null,
        spec: LadderSpec? = null,
        skip: SkipResolution? = null,
        decision: KeepDecision? = null,
        decorHeightPx: Float = 0f,
    ) {
        _byLevel[level] = (_byLevel[level] ?: 0) + 1
        if (resolution?.invalid == true) _invalid += 1
        if (resolution?.clamped == true) _clamped += 1
        if (spec?.indistinct == true) _indistinct += 1
        if (skip != null) {
            _filled += skip.filledCount
            if (skip.jumped) _jumped += 1
        }
        if (decision?.moved == true) _moved += 1
        if (decision?.oversize == true) _oversize += 1
        spec?.let { ladder ->
            ladder.tiers.zipWithNext { upper, lower -> upper.fontSizePx - lower.fontSizePx }
                .minOrNull()
                ?.let { gap ->
                    _minTierGapPx = if (_minTierGapPx == null) gap else minOf(_minTierGapPx!!, gap)
                }
        }
        _totalDecorHeightPx += decorHeightPx
    }

    /** 只读快照，供回执 / 调试导出，各口径逐项对齐本类计数。 */
    fun snapshot(): LadderStatsSnapshot = LadderStatsSnapshot(
        byLevel = _byLevel.toMap(),
        invalidCount = _invalid,
        clampedCount = _clamped,
        indistinctCount = _indistinct,
        filledCount = _filled,
        jumpedCount = _jumped,
        movedCount = _moved,
        oversizeCount = _oversize,
        minTierGapPx = _minTierGapPx,
        totalDecorHeightPx = _totalDecorHeightPx,
    )
}

/**
 * 只读统计快照：十组口径与 [LadderStats] 一一对应。
 *
 * @property byLevel 各档标题数；未出现的档不在表内。
 * @property invalidCount 未知档位回落 SECTION 次数。
 * @property clampedCount depth 越界钳制次数。
 * @property indistinctCount 相邻档字号差过小被钳阈值次数。
 * @property filledCount 补入占位层总数。
 * @property jumpedCount 跳级跨度超上限次数。
 * @property movedCount 整块挪下一页次数。
 * @property oversizeCount 标题超整版心独占一页次数。
 * @property minTierGapPx 最小相邻档字号差（px）；无规格入账时为 null。
 * @property totalDecorHeightPx 装饰块总高（px）。
 */
data class LadderStatsSnapshot(
    val byLevel: Map<HeadingLevel, Int>,
    val invalidCount: Int,
    val clampedCount: Int,
    val indistinctCount: Int,
    val filledCount: Int,
    val jumpedCount: Int,
    val movedCount: Int,
    val oversizeCount: Int,
    val minTierGapPx: Float?,
    val totalDecorHeightPx: Float,
)
