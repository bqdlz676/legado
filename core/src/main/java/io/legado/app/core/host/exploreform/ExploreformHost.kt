package io.legado.app.core.host.exploreform

/**
 * D21 发现页手卷槽位排布状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：卡数、卡宽、卡间距、可视宽 ≥0 合法，负值落 Failed；卡数为零落 COUNT_ZERO，
 * 卡宽为零落 WIDTH_ZERO，可视宽为零落 VISIBLE_ZERO；步进 = 卡宽 + 卡间距；
 * 末卡右边缘 = (卡数-1) * 步进 + 卡宽；可视内卡数按左边缘 < 可视宽逐格数；
 * 末卡右侧余宽 > 0 判需补位落 Degraded，建议补位卡数按余宽 / 步进向上取整；其余落 Ready。
 * nowMs 仅入参透传，不取系统时钟。
 */
class ExploreformHost {

    /** 当前排布结论（不可变，外部只读）。 */
    var state: FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        cardCount = 0,
        cardWidth = 0,
        cardGap = 0,
        visibleWidth = 0,
        step = 0,
        firstX = 0,
        lastRightEdge = 0,
        trailingWidth = 0,
        visibleCount = 0,
        needFiller = false,
        advisedFiller = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: FormStage = FormStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FormMark = FormMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ExploreformStats = ExploreformStats.Empty
        private set

    private var configured: Boolean = false

    /**
     * 事件入口：每条事件先计入事件总数，再分派到槽位排布或复位分支。
     * 先计总量是为了让观测打点连同非法与复位事件一起覆盖，不漏统计被拒收的入参。
     */
    fun dispatch(event: FormEvent): FormResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FormEvent.Inspect -> onInspect(event)
            FormEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: FormEvent.Inspect): FormResolution {
        if (e.cardCount < 0 || e.cardWidth < 0 || e.cardGap < 0 || e.visibleWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FormMark.INVALID
            lastHint = "exploreform-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FormStage.Failed
            return state
        }
        if (e.cardCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                countZeroCount = stats.countZeroCount + 1,
            )
            lastMark = FormMark.COUNT_ZERO
            lastHint = "exploreform-count-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.COUNT_ZERO,
                messageKey = "exploreform-count-zero",
                adviceKey = "exploreform-advice-wait-feed",
                resolved = false,
                cardCount = 0,
                cardWidth = e.cardWidth,
                cardGap = e.cardGap,
                visibleWidth = e.visibleWidth,
                step = 0,
                firstX = 0,
                lastRightEdge = 0,
                trailingWidth = 0,
                visibleCount = 0,
                needFiller = true,
                advisedFiller = MIN_FILLER,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        if (e.cardWidth == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                widthZeroCount = stats.widthZeroCount + 1,
            )
            lastMark = FormMark.WIDTH_ZERO
            lastHint = "exploreform-width-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.WIDTH_ZERO,
                messageKey = "exploreform-width-zero",
                adviceKey = "exploreform-advice-set-width",
                resolved = false,
                cardCount = e.cardCount,
                cardWidth = 0,
                cardGap = e.cardGap,
                visibleWidth = e.visibleWidth,
                step = 0,
                firstX = 0,
                lastRightEdge = 0,
                trailingWidth = 0,
                visibleCount = 0,
                needFiller = true,
                advisedFiller = MIN_FILLER,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        if (e.visibleWidth == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                visibleZeroCount = stats.visibleZeroCount + 1,
            )
            lastMark = FormMark.VISIBLE_ZERO
            lastHint = "exploreform-visible-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.VISIBLE_ZERO,
                messageKey = "exploreform-visible-zero",
                adviceKey = "exploreform-advice-set-viewport",
                resolved = false,
                cardCount = e.cardCount,
                cardWidth = e.cardWidth,
                cardGap = e.cardGap,
                visibleWidth = 0,
                step = e.cardWidth + e.cardGap,
                firstX = 0,
                lastRightEdge = 0,
                trailingWidth = 0,
                visibleCount = 0,
                needFiller = false,
                advisedFiller = 0,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        val step = e.cardWidth + e.cardGap
        val lastRightEdge = (e.cardCount - 1) * step + e.cardWidth
        val trailingRaw = e.visibleWidth - lastRightEdge
        val trailingWidth = if (trailingRaw > 0) trailingRaw else 0
        val visibleCount = computeVisibleCount(e.cardCount, step, e.visibleWidth)
        val needFiller = trailingWidth > 0
        val advisedFiller = if (needFiller) {
            val ceil = (trailingWidth + step - 1) / step
            if (ceil < MIN_FILLER) MIN_FILLER else ceil
        } else {
            0
        }
        if (needFiller) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                fillerCount = stats.fillerCount + 1,
            )
            lastMark = FormMark.NEED_FILLER
            lastHint = "exploreform-need-filler"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.NEED_FILLER,
                messageKey = "exploreform-need-filler",
                adviceKey = "exploreform-advice-pad-skeleton",
                resolved = false,
                cardCount = e.cardCount,
                cardWidth = e.cardWidth,
                cardGap = e.cardGap,
                visibleWidth = e.visibleWidth,
                step = step,
                firstX = 0,
                lastRightEdge = lastRightEdge,
                trailingWidth = trailingWidth,
                visibleCount = visibleCount,
                needFiller = true,
                advisedFiller = advisedFiller,
            )
            configured = true
            stage = FormStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = FormMark.READY
        lastHint = ""
        reasonCode = 0
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "exploreform-ready",
            adviceKey = "exploreform-advice-none",
            resolved = true,
            cardCount = e.cardCount,
            cardWidth = e.cardWidth,
            cardGap = e.cardGap,
            visibleWidth = e.visibleWidth,
            step = step,
            firstX = 0,
            lastRightEdge = lastRightEdge,
            trailingWidth = 0,
            visibleCount = visibleCount,
            needFiller = false,
            advisedFiller = 0,
        )
        configured = true
        stage = FormStage.Ready
        return state
    }

    /** 可视内卡数：左边缘 i*step < 可视宽；step 已保证 ≥1（卡宽 ≥1）。 */
    private fun computeVisibleCount(cardCount: Int, step: Int, visibleWidth: Int): Int {
        if (cardCount <= 0 || step <= 0 || visibleWidth <= 0) return 0
        val bySpan = (visibleWidth - 1) / step + 1
        return if (bySpan < cardCount) bySpan else cardCount
    }

    private fun onReset(): FormResolution {
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            cardCount = 0,
            cardWidth = 0,
            cardGap = 0,
            visibleWidth = 0,
            step = 0,
            firstX = 0,
            lastRightEdge = 0,
            trailingWidth = 0,
            visibleCount = 0,
            needFiller = false,
            advisedFiller = 0,
        )
        configured = false
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val MIN_FILLER = 1
    }
}
