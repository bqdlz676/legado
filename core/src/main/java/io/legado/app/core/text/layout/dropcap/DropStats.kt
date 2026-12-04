package io.legado.app.core.text.layout.dropcap

/**
 * 下沉链路运行统计：实例数、clamped / skipped / void 次数、让宽总行数、最窄可排宽。
 *
 * 〔记账口径〕计数与实现分离：规格钳制、行级跳过、首行悬空三类标记分散在落位与绕排两处，
 * 集中由本件收口，避免各模块自报口径漂移；对外只暴露只读快照，调试回执不得就地改计数。
 */
class DropStats {

    private var _instances = 0
    private var _clamped = 0
    private var _skipped = 0
    private var _void = 0
    private var _narrowedLines = 0
    private var _narrowestWidth: Float? = null

    /** 成型下沉实例数。 */
    val instances: Int get() = _instances

    /** 规格被钳制次数（sinkLines / columns 任一越界）。 */
    val clampedCount: Int get() = _clamped

    /** 行级跳过让宽次数。 */
    val skippedCount: Int get() = _skipped

    /** 首行悬空（下沉区过宽）次数。 */
    val voidCount: Int get() = _void

    /** 让宽总行数。 */
    val narrowedLineCount: Int get() = _narrowedLines

    /** 最窄可排宽；无让宽行时为 null。 */
    val narrowestWidth: Float? get() = _narrowestWidth

    /**
     * 记一条下沉实例：连带其绕排行结果一并入账。
     *
     * @param spec 落位规格；clamped 标记入账。
     * @param placement 落位结果；void 标记入账。
     * @param around 该实例的逐行绕排结果。
     */
    fun record(spec: DropSpec, placement: DropPlacement, around: List<AroundResult>) {
        _instances += 1
        if (spec.clamped) _clamped += 1
        if (placement.void) _void += 1
        for (result in around) {
            if (result.skipped) _skipped += 1
            if (result.narrowed) {
                _narrowedLines += 1
                val current = _narrowestWidth
                _narrowestWidth = if (current == null) result.usableWidth else minOf(current, result.usableWidth)
            }
        }
    }

    /** 只读快照，供回执 / 调试导出，各口径逐项对齐本类计数。 */
    fun snapshot(): DropStatsSnapshot = DropStatsSnapshot(
        instances = _instances,
        clampedCount = _clamped,
        skippedCount = _skipped,
        voidCount = _void,
        narrowedLineCount = _narrowedLines,
        narrowestWidth = _narrowestWidth,
    )
}

/**
 * 只读统计快照：六个口径与 [DropStats] 一一对应。
 *
 * @property instances 成型下沉实例数。
 * @property clampedCount 规格钳制次数。
 * @property skippedCount 行级跳过让宽次数。
 * @property voidCount 首行悬空次数。
 * @property narrowedLineCount 让宽总行数。
 * @property narrowestWidth 最窄可排宽；无让宽行为 null。
 */
data class DropStatsSnapshot(
    val instances: Int,
    val clampedCount: Int,
    val skippedCount: Int,
    val voidCount: Int,
    val narrowedLineCount: Int,
    val narrowestWidth: Float?,
)
