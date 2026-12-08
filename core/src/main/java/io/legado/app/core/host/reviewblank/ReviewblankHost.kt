package io.legado.app.core.host.reviewblank

/**
 * 空态裁决迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 无书评给 none 文案键与首评建议，落 Empty（判据①）；
 * - 评分不足给 lowRating 文案键与评分建议，落 Degraded（判据②）；
 * - 网络断给 network 文案键与重试建议，落 Failed，且优先级最高（判据③）；
 * - 计数负值钳到 0 并记 invalid（判据④）；
 * - ratingCount==MIN_RATINGS 归入 READY，不足下限才降级（判据⑤）；
 * - 四态 Ready / Degraded / Empty / Failed（判据⑥）。
 *
 * 边界兜底：断网优先于一切内容空态；空批次不抛错。
 *
 * 收口取舍：裁决优先级固定为断网 > 无书评 > 评分不足 > 齐备，多重命中归属唯一可对账；评分样本下限等号归 READY，贴线不降级；计数负值钳到 0 并记 invalid 留痕，不抛异常；断网优先于一切内容空态；空批次不抛错，回默认快照。
 */
class ReviewblankHost {

    /** 当前空态快照（不可变，外部只读）。 */
    var state: BlankState = BlankState.Empty
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReviewblankStage = ReviewblankStage.Empty
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReviewblankStats = ReviewblankStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReviewblankEvent): BlankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReviewblankEvent.Evaluate -> onEvaluate(event.reviewCount, event.ratingCount, event.online)
            ReviewblankEvent.Reset -> onReset()
        }
    }

    private fun onEvaluate(rawReview: Int, rawRating: Int, online: Boolean): BlankState {
        var invalid = false
        val reviewCount = clampNonNegative(rawReview) { invalid = true }
        val ratingCount = clampNonNegative(rawRating) { invalid = true }

        val case = when {
            !online -> BlankCase.OFFLINE
            reviewCount <= 0 -> BlankCase.NO_REVIEW
            ratingCount < BlankState.MIN_RATINGS -> BlankCase.LOW_RATING
            else -> BlankCase.READY
        }
        state = BlankState(
            copyKey = copyKeyOf(case),
            suggestion = suggestionOf(case),
            case = case,
        )
        stage = stageOf(case)
        stats = stats.copy(
            invalidCount = stats.invalidCount + (if (invalid) 1 else 0),
            offlineCount = stats.offlineCount + (if (case == BlankCase.OFFLINE) 1 else 0),
            lowRatingCount = stats.lowRatingCount + (if (case == BlankCase.LOW_RATING) 1 else 0),
            emptyCount = stats.emptyCount + (if (case == BlankCase.NO_REVIEW) 1 else 0),
            readyCount = stats.readyCount + (if (case == BlankCase.READY) 1 else 0),
        )
        return state
    }

    private fun onReset(): BlankState {
        state = BlankState.Empty
        stage = ReviewblankStage.Empty
        stats = stats.copy(resetCount = stats.resetCount + 1)
        return state
    }

    private fun clampNonNegative(raw: Int, markInvalid: () -> Unit): Int {
        if (raw < 0) {
            markInvalid()
            return 0
        }
        return raw
    }

    private fun copyKeyOf(case: BlankCase): String = when (case) {
        BlankCase.NO_REVIEW -> "review.blank.none"
        BlankCase.LOW_RATING -> "review.blank.lowRating"
        BlankCase.OFFLINE -> "review.blank.network"
        BlankCase.READY -> "review.blank.ready"
    }

    private fun suggestionOf(case: BlankCase): BlankSuggestion = when (case) {
        BlankCase.NO_REVIEW -> BlankSuggestion.WRITE_FIRST
        BlankCase.LOW_RATING -> BlankSuggestion.RATE_NOW
        BlankCase.OFFLINE -> BlankSuggestion.RETRY
        BlankCase.READY -> BlankSuggestion.NONE
    }

    private fun stageOf(case: BlankCase): ReviewblankStage = when (case) {
        BlankCase.NO_REVIEW -> ReviewblankStage.Empty
        BlankCase.LOW_RATING -> ReviewblankStage.Degraded
        BlankCase.OFFLINE -> ReviewblankStage.Failed
        BlankCase.READY -> ReviewblankStage.Ready
    }
}
