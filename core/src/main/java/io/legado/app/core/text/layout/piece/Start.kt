package io.legado.app.core.text.layout.piece

/**
 * 起排方式：接排当前页 / 另页起。
 */
enum class StartMode {

    /** INLINE：短篇能放进当前页，接排在页尾，不另起页。 */
    INLINE,

    /** FRESH_PAGE：另页起，散篇从新一页首行排起。 */
    FRESH_PAGE,
}

/**
 * 起排裁决回执：方式、钳制 / 回落 / 非法留痕。
 *
 * @property mode 实际起排方式。
 * @property minFreshLines 钳制后的「短篇」行数阈值；入参 ≤0 回落 [Start.DEFAULT_MIN_FRESH_LINES]。
 * @property assumed 阈值入参非法、按默认档假设采用。
 * @property clamped 当前页填充比例越界被钳回。
 * @property invalid 阈值非法、填充比例非法，或散篇本身非法。
 */
data class StartDecision(
    val mode: StartMode,
    val minFreshLines: Int,
    val assumed: Boolean,
    val clamped: Boolean,
    val invalid: Boolean,
)

/**
 * 起排裁决入口：短篇接排还是另页起。
 */
object Start {

    /** 阈值缺省档：minFreshLines 入参 ≤0 时回落到 8 行。 */
    const val DEFAULT_MIN_FRESH_LINES: Int = 8

    /**
     * 裁决一篇散篇接排还是另页起。
     *
     * 口径：lineCount ≤ 阈值且当前页未满 → [StartMode.INLINE]；否则 [StartMode.FRESH_PAGE]。
     * 行级余量（当前页还剩几行）由分页层按真实页容量复核，本层只拿填充比例判
     * 「当前页未满」，不持有行表。
     *
     * @param piece 待裁散篇；[Piece.invalid] 的篇不进起排判定，兜底另页起。
     * @param currentPageFilled 当前页填充比例，合法区间 [0,1]；越界钳回并标 [StartDecision.clamped]。
     * @param minFreshLines 短篇行数阈值；≤0 回落 [DEFAULT_MIN_FRESH_LINES] 标 [StartDecision.assumed]。
     */
    fun start(piece: Piece, currentPageFilled: Double, minFreshLines: Int): StartDecision {
        val minFreshInvalid = minFreshLines <= 0
        val safeMin = if (minFreshInvalid) DEFAULT_MIN_FRESH_LINES else minFreshLines

        val filledFinite = currentPageFilled.isFinite()
        val filledInRange = filledFinite && currentPageFilled >= 0.0 && currentPageFilled <= 1.0
        val safeFilled = when {
            !filledFinite -> 0.0
            currentPageFilled < 0.0 -> 0.0
            currentPageFilled > 1.0 -> 1.0
            else -> currentPageFilled
        }
        val clamped = !filledInRange

        if (piece.invalid) {
            return StartDecision(
                mode = StartMode.FRESH_PAGE,
                minFreshLines = safeMin,
                assumed = minFreshInvalid,
                clamped = clamped,
                invalid = true,
            )
        }

        val shortEnough = piece.lineCount <= safeMin
        val hasRoom = safeFilled < 1.0
        val mode = if (shortEnough && hasRoom) StartMode.INLINE else StartMode.FRESH_PAGE

        return StartDecision(
            mode = mode,
            minFreshLines = safeMin,
            assumed = minFreshInvalid,
            clamped = clamped,
            invalid = minFreshInvalid || clamped,
        )
    }
}
