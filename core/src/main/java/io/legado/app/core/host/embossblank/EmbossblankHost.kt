package io.legado.app.core.host.embossblank

/**
 * 压花空态判定迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：任一参数为负落 Failed；空态优先级为版心过小 → 图案为空 → 深度为 0；
 * 仅 NONE 记 viable；版心处于 [MIN_FRAME, BORDER_FRAME) 临界区间仍可用但记 Degraded。
 */
class EmbossblankHost {

    /** 当前判定结果（不可变，外部只读）。 */
    var state: BlankResult = BlankResult(kind = BlankKind.NONE, copyKey = "", suggestion = "", advisedDepth = 0, viable = false)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 最近一次事件时间戳；未判定为 0。 */
    var lastEventMs: Long = 0L
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: EmbossblankStats = EmbossblankStats.Empty
        private set

    private var configured: Boolean = false

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分派到空态判定或复位分支。
     * 先计总量是为了让观测打点覆盖被拒与复位事件，避免漏统计非法输入。
     */
    fun dispatch(event: BlankEvent): BlankResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Define -> onDefine(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onDefine(e: BlankEvent.Define): BlankResult {
        if (e.depth < 0 || e.patternRows < 0 || e.patternCols < 0 || e.frameWidth < 0 || e.frameHeight < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "invalid-emboss-blank"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            lastEventMs = e.nowMs
            return state
        }
        val kind = detectKind(e)
        val copyKey = keyOf(kind)
        val suggestion = suggestionOf(kind)
        val advisedDepth = advisedDepthOf(kind, e.depth)
        val viable = kind == BlankKind.NONE
        state = BlankResult(kind = kind, copyKey = copyKey, suggestion = suggestion, advisedDepth = advisedDepth, viable = viable)
        configured = true
        reasonCode = 0
        lastEventMs = e.nowMs
        when (kind) {
            BlankKind.FRAME_SMALL -> {
                stats = stats.copy(blankFrameSmall = stats.blankFrameSmall + 1)
                lastMark = BlankMark.BLANK_FRAME_SMALL
                stage = BlankStage.Empty
            }
            BlankKind.PATTERN_EMPTY -> {
                stats = stats.copy(blankPatternEmpty = stats.blankPatternEmpty + 1)
                lastMark = BlankMark.BLANK_PATTERN_EMPTY
                stage = BlankStage.Empty
            }
            BlankKind.DEPTH_ZERO -> {
                stats = stats.copy(blankDepthZero = stats.blankDepthZero + 1)
                lastMark = BlankMark.BLANK_DEPTH_ZERO
                stage = BlankStage.Empty
            }
            else -> {
                stats = stats.copy(viableCount = stats.viableCount + 1)
                val borderline = e.frameWidth < BORDER_FRAME || e.frameHeight < BORDER_FRAME
                lastMark = if (borderline) BlankMark.BORDERLINE else BlankMark.READY
                stage = if (borderline) BlankStage.Degraded else BlankStage.Ready
            }
        }
        return state
    }

    /** 空态优先级：几何硬约束先于排布，排布先于深度。 */
    private fun detectKind(e: BlankEvent.Define): Int {
        if (e.frameWidth < MIN_FRAME || e.frameHeight < MIN_FRAME) return BlankKind.FRAME_SMALL
        if (e.patternRows == 0 || e.patternCols == 0) return BlankKind.PATTERN_EMPTY
        if (e.depth == 0) return BlankKind.DEPTH_ZERO
        return BlankKind.NONE
    }

    private fun keyOf(kind: Int): String = when (kind) {
        BlankKind.DEPTH_ZERO -> KEY_DEPTH_ZERO
        BlankKind.PATTERN_EMPTY -> KEY_PATTERN_EMPTY
        BlankKind.FRAME_SMALL -> KEY_FRAME_SMALL
        else -> KEY_NONE
    }

    private fun suggestionOf(kind: Int): String = when (kind) {
        BlankKind.DEPTH_ZERO -> SUGGEST_DEPTH_ZERO
        BlankKind.PATTERN_EMPTY -> SUGGEST_PATTERN_EMPTY
        BlankKind.FRAME_SMALL -> SUGGEST_FRAME_SMALL
        else -> SUGGEST_NONE
    }

    private fun advisedDepthOf(kind: Int, depth: Int): Int = when (kind) {
        BlankKind.FRAME_SMALL -> ADVISED_FRAME
        BlankKind.PATTERN_EMPTY -> ADVISED_PATTERN
        BlankKind.DEPTH_ZERO -> ADVISED_DEPTH
        else -> depth.coerceIn(DEPTH_MIN, DEPTH_MAX)
    }

    private fun onReset(): BlankResult {
        state = BlankResult(kind = BlankKind.NONE, copyKey = "", suggestion = "", advisedDepth = 0, viable = false)
        configured = false
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.READY
        lastHint = ""
        lastEventMs = 0L
        return state
    }

    companion object {
        const val MIN_FRAME = 40
        const val BORDER_FRAME = 60
        const val DEPTH_MIN = 1
        const val DEPTH_MAX = 10
        const val ADVISED_FRAME = 1
        const val ADVISED_PATTERN = 2
        const val ADVISED_DEPTH = 3
        const val KEY_NONE = "emboss.blank.none"
        const val KEY_DEPTH_ZERO = "emboss.blank.depth-zero"
        const val KEY_PATTERN_EMPTY = "emboss.blank.pattern-empty"
        const val KEY_FRAME_SMALL = "emboss.blank.frame-small"
        const val SUGGEST_NONE = "当前压花参数可用"
        const val SUGGEST_DEPTH_ZERO = "加深压花深度至 3 以上"
        const val SUGGEST_PATTERN_EMPTY = "至少排布一行一列图案单元"
        const val SUGGEST_FRAME_SMALL = "放大版心或缩减图案间距"
        const val CODE_INVALID_INPUT = 1
    }
}
