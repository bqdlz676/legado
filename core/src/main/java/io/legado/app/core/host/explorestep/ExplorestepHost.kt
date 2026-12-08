package io.legado.app.core.host.explorestep

/**
 * D21 发现页手卷步进状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：当前偏移、内容总宽、可视宽 ≥0 合法，负值落 Failed；拖动位移允许带符号；
 * 可视宽为零落 VISIBLE_ZERO，内容宽为零落 CONTENT_ZERO；原始偏移 = 当前偏移 + 拖动位移；
 * 可滑上限 = 内容总宽 - 可视宽（内容短时记 0）；新偏移夹紧到 0..上限；
 * 内容宽 < 三屏可视宽判可无限右划并按三屏铺底落 Degraded；触底落 Ready（AT_BOTTOM）；其余落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class ExplorestepHost {

    /** 当前步进结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        offset = 0,
        dragDelta = 0,
        contentWidth = 0,
        visibleWidth = 0,
        rawOffset = 0,
        newOffset = 0,
        maxOffset = 0,
        trailing = 0,
        reachedBottom = false,
        infiniteRight = false,
        paddedContentWidth = 0,
        padScreens = PAD_SCREENS,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: StepStage = StepStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StepMark = StepMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ExplorestepStats = ExplorestepStats.Empty
        private set

    private var configured: Boolean = false

    /**
     * 事件入口：每条事件先计入事件总数，再分派到步进探测或复位分支。
     * 先计总量是为了让观测打点连同非法与复位事件一起覆盖，不漏统计被拒收的入参。
     */
    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Probe -> onProbe(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onProbe(e: StepEvent.Probe): StepResolution {
        if (e.offset < 0 || e.contentWidth < 0 || e.visibleWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "explorestep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.visibleWidth == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                visibleZeroCount = stats.visibleZeroCount + 1,
            )
            lastMark = StepMark.VISIBLE_ZERO
            lastHint = "explorestep-visible-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.VISIBLE_ZERO,
                messageKey = "explorestep-visible-zero",
                adviceKey = "explorestep-advice-set-viewport",
                resolved = false,
                offset = e.offset,
                dragDelta = e.dragDelta,
                contentWidth = e.contentWidth,
                visibleWidth = 0,
                rawOffset = 0,
                newOffset = 0,
                maxOffset = 0,
                trailing = 0,
                reachedBottom = false,
                infiniteRight = false,
                paddedContentWidth = 0,
                padScreens = PAD_SCREENS,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.contentWidth == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                contentZeroCount = stats.contentZeroCount + 1,
            )
            lastMark = StepMark.CONTENT_ZERO
            lastHint = "explorestep-content-zero"
            reasonCode = 0
            state = StepResolution(
                reason = StepReason.CONTENT_ZERO,
                messageKey = "explorestep-content-zero",
                adviceKey = "explorestep-advice-wait-feed",
                resolved = false,
                offset = e.offset,
                dragDelta = e.dragDelta,
                contentWidth = 0,
                visibleWidth = e.visibleWidth,
                rawOffset = 0,
                newOffset = 0,
                maxOffset = 0,
                trailing = 0,
                reachedBottom = false,
                infiniteRight = true,
                paddedContentWidth = PAD_SCREENS * e.visibleWidth,
                padScreens = PAD_SCREENS,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val rawOffset = e.offset + e.dragDelta
        val maxOffset = if (e.contentWidth > e.visibleWidth) e.contentWidth - e.visibleWidth else 0
        val newOffset = clamp(rawOffset, 0, maxOffset)
        val trailing = maxOffset - newOffset
        val reachedBottom = maxOffset > 0 && newOffset == maxOffset
        val padWidth = PAD_SCREENS * e.visibleWidth
        val infiniteRight = e.contentWidth < padWidth
        val paddedContentWidth = if (e.contentWidth > padWidth) e.contentWidth else padWidth
        when {
            reachedBottom -> {
                stats = stats.copy(readyCount = stats.readyCount + 1, bottomCount = stats.bottomCount + 1)
                lastMark = StepMark.AT_BOTTOM
                lastHint = "explorestep-at-bottom"
                reasonCode = 0
                state = StepResolution(
                    reason = StepReason.AT_BOTTOM,
                    messageKey = "explorestep-at-bottom",
                    adviceKey = "explorestep-advice-none",
                    resolved = true,
                    offset = e.offset,
                    dragDelta = e.dragDelta,
                    contentWidth = e.contentWidth,
                    visibleWidth = e.visibleWidth,
                    rawOffset = rawOffset,
                    newOffset = newOffset,
                    maxOffset = maxOffset,
                    trailing = trailing,
                    reachedBottom = true,
                    infiniteRight = infiniteRight,
                    paddedContentWidth = paddedContentWidth,
                    padScreens = PAD_SCREENS,
                )
                configured = true
                stage = StepStage.Ready
            }
            infiniteRight -> {
                stats = stats.copy(
                    degradedCount = stats.degradedCount + 1,
                    paddedCount = stats.paddedCount + 1,
                )
                lastMark = StepMark.PADDED
                lastHint = "explorestep-padded"
                reasonCode = 0
                state = StepResolution(
                    reason = StepReason.PADDED,
                    messageKey = "explorestep-padded",
                    adviceKey = "explorestep-advice-pad-three-screens",
                    resolved = false,
                    offset = e.offset,
                    dragDelta = e.dragDelta,
                    contentWidth = e.contentWidth,
                    visibleWidth = e.visibleWidth,
                    rawOffset = rawOffset,
                    newOffset = newOffset,
                    maxOffset = maxOffset,
                    trailing = trailing,
                    reachedBottom = false,
                    infiniteRight = true,
                    paddedContentWidth = paddedContentWidth,
                    padScreens = PAD_SCREENS,
                )
                configured = true
                stage = StepStage.Degraded
            }
            else -> {
                stats = stats.copy(readyCount = stats.readyCount + 1)
                lastMark = StepMark.READY
                lastHint = ""
                reasonCode = 0
                state = StepResolution(
                    reason = StepReason.READY,
                    messageKey = "explorestep-ready",
                    adviceKey = "explorestep-advice-none",
                    resolved = true,
                    offset = e.offset,
                    dragDelta = e.dragDelta,
                    contentWidth = e.contentWidth,
                    visibleWidth = e.visibleWidth,
                    rawOffset = rawOffset,
                    newOffset = newOffset,
                    maxOffset = maxOffset,
                    trailing = trailing,
                    reachedBottom = false,
                    infiniteRight = false,
                    paddedContentWidth = paddedContentWidth,
                    padScreens = PAD_SCREENS,
                )
                configured = true
                stage = StepStage.Ready
            }
        }
        return state
    }

    private fun clamp(value: Int, low: Int, high: Int): Int {
        val floor = if (value < low) low else value
        return if (floor > high) high else floor
    }

    private fun onReset(): StepResolution {
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            offset = 0,
            dragDelta = 0,
            contentWidth = 0,
            visibleWidth = 0,
            rawOffset = 0,
            newOffset = 0,
            maxOffset = 0,
            trailing = 0,
            reachedBottom = false,
            infiniteRight = false,
            paddedContentWidth = 0,
            padScreens = PAD_SCREENS,
        )
        configured = false
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val PAD_SCREENS = 3
    }
}
