package io.legado.app.core.readpace.forecast

/**
 * 完成时刻估算纯函数内核：按剩余字数与今日已读节奏推算完成时刻，判当日 / 跨日，
 * 数据不足回不确定态。
 *
 * 为什么是纯对象：不读系统时钟、不持有可变状态；同一入参两次估算结果完全一致，
 * 离线可重放、测试可固定断言。与 `core.goal.progress.target.GoalTargetKeeper` 的职责差异：
 * 既有件管目标值设定与周期归档，本件只管完成时刻预测，两套 FQN 隔离互不引用。
 */
object ForecastEstimator {

    /** 一分钟毫秒数；节奏折算集中定义，避免换算处散落魔法数。 */
    const val MS_PER_MINUTE: Long = 60_000L

    /** 一日毫秒数；跨日判定的固定常量。 */
    const val DAY_MS: Long = 86_400_000L

    /** 原因：剩余字数非正，已读完。 */
    const val REASON_DONE: String = "already-finished"

    /** 原因：今日已读字数非正，无节奏样本。 */
    const val REASON_NO_WORDS: String = "today-words-non-positive"

    /** 原因：今日已读时长非正，无法折算速率。 */
    const val REASON_NO_ELAPSED: String = "today-elapsed-non-positive"

    /** 原因：当前时刻为负，时刻非法。 */
    const val REASON_BAD_NOW: String = "now-timestamp-negative"

    /**
     * 估算完成时刻。
     *
     * 规则：剩余字数 ≤ 0 → [ForecastStatus.Done]；时刻为负、今日字数 ≤ 0、今日时长 ≤ 0
     * 任一不满足 → [ForecastStatus.Uncertain]，时刻 / 时长 / 天数兜底为 0；否则按
     * 「剩余字数 × 今日时长 / 今日字数」向上取整得剩余耗时，完成时刻 = 当前时刻 + 剩余耗时；
     * 完成日与今日日序号相同为 [ForecastStatus.SameDay]，更晚为 [ForecastStatus.CrossDay]
     * 并给出跨日天数。日界换算纯算术，不引 java.time。
     */
    fun forecast(req: ForecastRequest): ForecastResult {
        // 已读完分支：不依赖今日节奏，完成时刻即当前时刻。
        if (req.remainingWords <= 0L) {
            return ForecastResult(
                status = ForecastStatus.Done,
                finishAtMs = req.nowMs,
                remainingMs = 0L,
                daysAhead = 0,
                wordsPerMinute = 0L,
                reason = REASON_DONE,
            )
        }

        // 不确定分支逐条判：任一输入不合法都不做除法，避免除零或负速率污染预测。
        if (req.nowMs < 0L) {
            return uncertain(REASON_BAD_NOW)
        }
        if (req.readWordsToday <= 0L) {
            return uncertain(REASON_NO_WORDS)
        }
        if (req.elapsedMsToday <= 0L) {
            return uncertain(REASON_NO_ELAPSED)
        }

        // 剩余耗时按今日速率折算：分子分母均为正，向上取整保证不低估剩余时间。
        val remainingMs = ceilDiv(req.remainingWords * req.elapsedMsToday, req.readWordsToday)
        val finishAtMs = req.nowMs + remainingMs
        val wordsPerMinute = req.readWordsToday * MS_PER_MINUTE / req.elapsedMsToday

        // 日序号纯算术比较：偏移后 floorDiv 取日，跨日天数 = 完成日 - 今日。
        val offsetMs = req.offsetSeconds * 1_000L
        val todayDay = (req.nowMs + offsetMs).floorDiv(DAY_MS)
        val finishDay = (finishAtMs + offsetMs).floorDiv(DAY_MS)
        val daysAhead = (finishDay - todayDay).toInt()

        val status = if (daysAhead <= 0) {
            ForecastStatus.SameDay
        } else {
            ForecastStatus.CrossDay
        }

        return ForecastResult(
            status = status,
            finishAtMs = finishAtMs,
            remainingMs = remainingMs,
            daysAhead = daysAhead.coerceAtLeast(0),
            wordsPerMinute = wordsPerMinute,
            reason = "",
        )
    }

    /** 不确定态兜底：所有派生量置 0，原因带回溯标识，上层必须走占位分支。 */
    private fun uncertain(reason: String): ForecastResult = ForecastResult(
        status = ForecastStatus.Uncertain,
        finishAtMs = 0L,
        remainingMs = 0L,
        daysAhead = 0,
        wordsPerMinute = 0L,
        reason = reason,
    )

    /** 正整数向上取整除法：a、b 均 > 0 时 (a + b - 1) / b。 */
    private fun ceilDiv(a: Long, b: Long): Long = (a + b - 1L) / b
}
