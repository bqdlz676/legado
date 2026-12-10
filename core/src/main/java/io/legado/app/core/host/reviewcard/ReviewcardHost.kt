package io.legado.app.core.host.reviewcard

/**
 * 短评卡片装配迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 正文超 MAX_CHARS 截断为 MAX_CHARS-1 字加省略号，记 truncated（判据①）；
 * - 星级钳到 [1, 5]：负入参归 1 记 invalid，超 5 记 capped（判据②）；
 * - 时长钳到 [0, MAX_MIN]：负入参归 0 记 invalid，超上限记 capped（判据③）；
 * - 序列保持装配先后顺序，被拒条目不进序列（判据④）；
 * - reviewKey 为空或正文为空拒绝装配记 rejected（判据⑤）；
 * - 四态 Ready / Degraded(有 invalid/capped/truncated) / Empty(未装配) / Failed（判据⑥）。
 *
 * 边界兜底：数值双向钳制；空作者回退匿名；序列永不为 null。
 *
 * 收口取舍：星级 / 时长双向钳到合法闭区间而不是丢弃条目，是为了保住卡片序列的完整性，
 * 越界与截断另以标记和统计留痕，面板可据此识别「被改过」的卡片；空键 / 空正文直接拒绝装配，
 * 避免占位空卡混进有序序列。
 */
class ReviewcardHost {

    /** 当前卡片序列快照（不可变，外部只读），按装配先后排列。 */
    var state: List<CardItem> = emptyList()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReviewcardStage = ReviewcardStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CardMark = CardMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReviewcardStats = ReviewcardStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReviewcardEvent): List<CardItem> {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = CardMark.PLAIN
        return when (event) {
            is ReviewcardEvent.Assemble -> onAssemble(event.reviewKey, event.author, event.text, event.score, event.readMinutes, event.nowMs)
            is ReviewcardEvent.Retire -> onRetire(event.reviewKey)
            ReviewcardEvent.Reset -> onReset()
        }
    }

    private fun onAssemble(reviewKey: String, author: String, text: String, rawScore: Int, rawMinutes: Int, nowMs: Long): List<CardItem> {
        if (reviewKey.trim().isEmpty() || text.trim().isEmpty()) {
            lastMark = CardMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stage = deriveStage()
            return state
        }
        configured = true

        var invalid = false
        var capped = false

        val score = clampScore(rawScore) { low, high ->
            when {
                rawScore < 1 -> {
                    invalid = true
                    low
                }
                rawScore > 5 -> {
                    capped = true
                    high
                }
                else -> rawScore
            }
        }
        val readMinutes = clampMinutes(rawMinutes) { low, high ->
            when {
                rawMinutes < 0 -> {
                    invalid = true
                    low
                }
                rawMinutes > CardItem.MAX_MIN -> {
                    capped = true
                    high
                }
                else -> rawMinutes
            }
        }

        var truncated = false
        val excerpt = truncateText(text) {
            truncated = true
        }

        val resolvedAuthor = if (author.trim().isEmpty()) CardItem.ANONYMOUS else author.trim()
        val card = CardItem(
            reviewKey = reviewKey.trim(),
            author = resolvedAuthor,
            excerpt = excerpt,
            score = score,
            readMinutes = readMinutes,
            timeMs = nowMs,
            truncated = truncated,
        )
        state = state + card

        lastMark = resolveMark(invalid, capped, truncated)
        stats = stats.copy(
            invalidCount = stats.invalidCount + (if (invalid) 1 else 0),
            cappedCount = stats.cappedCount + (if (capped) 1 else 0),
            truncatedCount = stats.truncatedCount + (if (truncated) 1 else 0),
            successCount = stats.successCount + 1,
        )
        stage = deriveStage()
        return state
    }

    private fun onRetire(reviewKey: String): List<CardItem> {
        val key = reviewKey.trim()
        if (key.isEmpty() || state.none { it.reviewKey == key }) {
            lastMark = CardMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stage = deriveStage()
            return state
        }
        state = state.filterNot { it.reviewKey == key }
        lastMark = CardMark.RETIRED
        stats = stats.copy(retiredCount = stats.retiredCount + 1)
        stage = deriveStage()
        return state
    }

    private fun onReset(): List<CardItem> {
        state = emptyList()
        configured = false
        lastMark = CardMark.PLAIN
        stage = ReviewcardStage.Empty
        return state
    }

    private fun clampScore(raw: Int, pick: (low: Int, high: Int) -> Int): Int = pick(1, 5)

    private fun clampMinutes(raw: Int, pick: (low: Int, high: Int) -> Int): Int = pick(0, CardItem.MAX_MIN)

    /** 超长截断：保留 MAX_CHARS-1 字并补省略号；未超长原样返回。 */
    private fun truncateText(text: String, onCut: () -> Unit): String {
        if (text.length <= CardItem.MAX_CHARS) return text
        onCut()
        return text.substring(0, CardItem.MAX_CHARS - 1) + "…"
    }

    private fun resolveMark(invalid: Boolean, capped: Boolean, truncated: Boolean): CardMark {
        if (invalid) return CardMark.INVALID
        if (capped) return CardMark.CAPPED
        if (truncated) return CardMark.TRUNCATED
        return CardMark.PLAIN
    }

    private fun deriveStage(): ReviewcardStage {
        if (stats.invalidCount > 0 || stats.cappedCount > 0 || stats.truncatedCount > 0) return ReviewcardStage.Degraded
        if (!configured) return ReviewcardStage.Empty
        return ReviewcardStage.Ready
    }
}
