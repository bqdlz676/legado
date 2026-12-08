package io.legado.app.core.host.statustip

/**
 * 阅读提示迁移器（纯 JVM，可单测）。
 *
 * 判据对应：
 * - 预计剩余阅读分钟：章节字数 ÷ 固定阅读速度，向上取整到整分钟；
 * - 休息提示：累计阅读满 45 分钟置 restPrompt；
 * - 文案键：休息优先 tip.rest，剩余不足一分钟 tip.near-done，常规 tip.remain；
 * - 字数为 0 走 Empty；时长为负或字数为负走 Failed；时长超单日上限钳制走 Degraded。
 */
class StatusTipHost {

    /** 最近一次收口结果；初始为未读数空态，不使用 null。 */
    var outcome: TipOutcome = TipOutcome.Empty(
        reasonKey = "tip.initial",
        suggestion = "尚未收到阅读时长与章节字数，提示条先留空",
    )
        private set

    /** 只读累计统计，不参与状态判定。 */
    var stats: StatusTipStats = StatusTipStats.Empty
        private set

    /**
     * 由阅读时长与章节字数收口剩余分钟、休息标志与文案键。
     *
     * @param readMinutes 本次累计阅读分钟数，必须非负。
     * @param chapterChars 当前章节正文字数，必须非负。
     */
    fun resolve(readMinutes: Int, chapterChars: Int): TipOutcome {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        if (readMinutes < 0 || chapterChars < 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            outcome = TipOutcome.Failed(
                errorKey = "tip.input-negative",
                suggestion = "阅读时长或章节字数为负，丢弃本次提示刷新",
            )
            return outcome
        }
        if (chapterChars == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            outcome = TipOutcome.Empty(
                reasonKey = "tip.chapter-empty",
                suggestion = "当前章节尚无正文，暂不估算剩余时长",
            )
            return outcome
        }
        if (readMinutes > TipConst.MAX_READ_MINUTES) {
            val clampedMinutes = TipConst.MAX_READ_MINUTES
            val remain = remainMinutes(chapterChars)
            val restPrompt = restPromptOf(clampedMinutes)
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            outcome = TipOutcome.Degraded(
                remainMinutes = remain,
                restPrompt = restPrompt,
                textKey = textKey(restPrompt, remain),
                note = "minutes-out-of-range",
                readMinutes = clampedMinutes,
                chapterChars = chapterChars,
            )
            return outcome
        }
        val remain = remainMinutes(chapterChars)
        val restPrompt = restPromptOf(readMinutes)
        stats = stats.copy(readyCount = stats.readyCount + 1)
        if (restPrompt) {
            stats = stats.copy(restCount = stats.restCount + 1)
        }
        outcome = TipOutcome.Ready(
            remainMinutes = remain,
            restPrompt = restPrompt,
            textKey = textKey(restPrompt, remain),
            readMinutes = readMinutes,
            chapterChars = chapterChars,
        )
        return outcome
    }

    /** 剩余分钟：字数按阅读速度向上取整，整除时不向上多算一分钟。 */
    private fun remainMinutes(chapterChars: Int): Int {
        val speed = TipConst.SPEED_CHARS_PER_MIN
        return (chapterChars + speed - 1) / speed
    }

    /** 休息判定：达到休息周期即提醒。 */
    private fun restPromptOf(readMinutes: Int): Boolean = readMinutes >= TipConst.REST_EVERY_MIN

    /** 文案键优先级：休息 > 临近读完 > 常规剩余。 */
    private fun textKey(restPrompt: Boolean, remain: Int): String = when {
        restPrompt -> "tip.rest"
        remain <= 1 -> "tip.near-done"
        else -> "tip.remain"
    }
}
