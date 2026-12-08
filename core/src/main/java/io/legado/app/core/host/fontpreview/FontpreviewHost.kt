package io.legado.app.core.host.fontpreview

/**
 * 预览行装配状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：按字号折算每行字数，按行距折算一屏行数；
 * - 判据②：一屏容量 = 每行字数 × 一屏行数；
 * - 判据③：示例文本按容量截断，截断点取容量与长度较小者；
 * - 判据④：字号 / 倍数越界给 Degraded，并回落默认字号与推荐倍数；
 * - 判据⑤：版面非正数拒收落 Empty；空文本单独计数；
 * - 判据⑥：Ready / Degraded(有越界) / Empty(未拿到版面) / Failed(负值不变量)。
 *
 * 时间口径：本包不读系统时钟；如需时刻序列由事件入参携带。
 */
class FontpreviewHost {

    /** 当前预览快照（不可变，外部只读）。 */
    var state: FontpreviewState = FontpreviewState(
        sizeX10 = FontpreviewSpec.DEFAULT_SIZE_X10,
        ratioX100 = FontpreviewSpec.DEFAULT_RATIO_X100,
        charsPerLine = 0,
        linesPerPage = 0,
        capacityChars = 0,
        cutIndex = 0,
        previewText = "",
    )
        private set

    /** 宿主显式四态。 */
    var stage: FontpreviewStage = FontpreviewStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件处置标记。 */
    var lastMark: FontpreviewMark = FontpreviewMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FontpreviewStats = FontpreviewStats.Empty
        private set

    /** 是否出现过越界（Degraded 口径，一旦落定不被常规事件覆盖）。 */
    private var hasDegraded: Boolean = false

    /** 是否已拿到有效版面。 */
    private var pageSet: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；装配与复位两条支路在此收口，避免旁路直接改态。 */
    fun dispatch(event: FontpreviewEvent): FontpreviewState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FontpreviewEvent.Assemble -> onAssemble(
                event.sizeX10,
                event.ratioX100,
                event.pageWidthPx,
                event.pageHeightPx,
                event.text,
            )
            FontpreviewEvent.Reset -> onReset()
        }
    }

    /** 判据①②③④⑤：一次装配全流程。 */
    private fun onAssemble(
        sizeX10: Int,
        ratioX100: Int,
        pageWidthPx: Int,
        pageHeightPx: Int,
        text: String,
    ): FontpreviewState {
        if (sizeX10 < 0 || ratioX100 < 0 || pageWidthPx < 0 || pageHeightPx < 0) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stage = FontpreviewStage.Failed
            reason = "negative layout value"
            lastMark = FontpreviewMark.INVALID
            lastHint = "negative-layout"
            return state
        }
        if (pageWidthPx <= 0 || pageHeightPx <= 0) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            pageSet = false
            stage = FontpreviewStage.Empty
            lastMark = FontpreviewMark.REJECTED
            lastHint = "no-page"
            state = zeroState()
            return state
        }

        var size = sizeX10
        var ratio = ratioX100
        val sizeBad = size !in FontpreviewSpec.MIN_SIZE_X10..FontpreviewSpec.MAX_SIZE_X10
        val ratioBad = ratio !in FontpreviewSpec.MIN_RATIO_X100..FontpreviewSpec.MAX_RATIO_X100
        if (sizeBad || ratioBad) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
            hasDegraded = true
            size = FontpreviewSpec.DEFAULT_SIZE_X10
            ratio = FontpreviewSpec.DEFAULT_RATIO_X100
        }

        val lineH = FontpreviewSpec.lineHeightPx(size, ratio)
        if (lineH <= 0) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stage = FontpreviewStage.Empty
            lastMark = FontpreviewMark.REJECTED
            lastHint = "zero-line-height"
            state = zeroState()
            return state
        }

        pageSet = true
        val chars = FontpreviewSpec.charsPerLine(size, pageWidthPx)
        val lines = FontpreviewSpec.linesPerPage(pageHeightPx, lineH)
        val capacity = chars * lines
        val cut = FontpreviewSpec.cutIndex(text.length, capacity)
        val preview = text.substring(0, cut)

        stats = stats.copy(assembleCount = stats.assembleCount + 1)
        if (text.isEmpty()) {
            stats = stats.copy(emptyTextCount = stats.emptyTextCount + 1)
            lastMark = FontpreviewMark.EMPTY_TEXT
            lastHint = "empty-text"
        } else if (capacity < text.length) {
            stats = stats.copy(truncatedCount = stats.truncatedCount + 1)
            lastMark = FontpreviewMark.TRUNCATED
            lastHint = "truncated"
        } else {
            lastMark = FontpreviewMark.PLAIN
            lastHint = null
        }

        state = FontpreviewState(
            sizeX10 = size,
            ratioX100 = ratio,
            charsPerLine = chars,
            linesPerPage = lines,
            capacityChars = capacity,
            cutIndex = cut,
            previewText = preview,
        )
        refreshStage()
        return state
    }

    /** 复位到初始快照；累计统计不清零。 */
    private fun onReset(): FontpreviewState {
        state = zeroState()
        pageSet = false
        hasDegraded = false
        stage = FontpreviewStage.Empty
        reason = null
        lastMark = FontpreviewMark.PLAIN
        lastHint = null
        return state
    }

    /** 全零初始快照。 */
    private fun zeroState(): FontpreviewState = FontpreviewState(
        sizeX10 = FontpreviewSpec.DEFAULT_SIZE_X10,
        ratioX100 = FontpreviewSpec.DEFAULT_RATIO_X100,
        charsPerLine = 0,
        linesPerPage = 0,
        capacityChars = 0,
        cutIndex = 0,
        previewText = "",
    )

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == FontpreviewStage.Failed) return
        stage = when {
            hasDegraded -> FontpreviewStage.Degraded
            !pageSet -> FontpreviewStage.Empty
            else -> FontpreviewStage.Ready
        }
    }
}
