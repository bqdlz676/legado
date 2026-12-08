package io.legado.app.core.host.prefetchcalc

/**
 * 预取收益估算宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 估算口径：
 * - 每页按 [WORDS_PER_PAGE] 字折算；翻一页等待毫秒 = 60000 / 速度（整数除法）；
 * - 单章节省毫秒 = 折算页数 × 翻页等待毫秒；已缓存章恒为 0；
 * - 优先级按节省毫秒降序，并列时章下标小者靠前；排名从 1 起，已缓存章记 0；
 * - 速度低于 [MIN_SPEED] 或字数为负进 Failed；规则列表为空落 Empty；
 * - 速度不超过 [LOW_SPEED] 视为低速阅读，估算偏粗，落 Degraded。
 */
class PrefetchcalcHost {

    /** 当前估算只读快照（不可变，外部只读）。 */
    var state: EstimateState = EstimateState(emptyList(), 0, 0, 0L, "")
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: EstimateStage = EstimateStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: EstimateMark = EstimateMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PrefetchcalcStats = PrefetchcalcStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: EstimateEvent): EstimateState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is EstimateEvent.Estimate -> onEstimate(event.rules, event.speedPagesPerMin, event.nowMs)
            EstimateEvent.Reset -> onReset()
        }
    }

    private fun onEstimate(rules: List<EstimateRule>, speed: Int, nowMs: Long): EstimateState {
        if (speed < MIN_SPEED) {
            stage = EstimateStage.Failed
            reason = "翻页速度非法：speed=$speed"
            lastMark = EstimateMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            state = EstimateState(emptyList(), 0, speed, nowMs, reason)
            return state
        }
        for (rule in rules) {
            if (rule.wordCount < 0) {
                stage = EstimateStage.Failed
                reason = "章字数为负：index=${rule.chapterIndex}, wordCount=${rule.wordCount}"
                lastMark = EstimateMark.INVALID
                stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
                state = EstimateState(emptyList(), 0, speed, nowMs, reason)
                return state
            }
        }
        if (rules.isEmpty()) {
            stage = EstimateStage.Empty
            reason = ""
            lastMark = EstimateMark.PLAIN
            state = EstimateState(emptyList(), 0, speed, nowMs, reason)
            return state
        }
        val pageMs = MS_PER_MINUTE / speed
        val raw = rules.map { rule ->
            val pages = if (rule.wordCount <= 0) 0 else (rule.wordCount + WORDS_PER_PAGE - 1) / WORDS_PER_PAGE
            val saved = if (rule.alreadyCached) 0 else pages * pageMs
            EstimateEntry(rule.chapterIndex, rule.wordCount, saved, 0, rule.alreadyCached)
        }
        val ranked = rank(raw)
        val totalSaved = ranked.sumOf { it.savedMs }
        val cachedCount = ranked.count { it.cached }
        val lowSpeed = speed <= LOW_SPEED
        stage = if (lowSpeed) EstimateStage.Degraded else EstimateStage.Ready
        reason = if (lowSpeed) "低速阅读，收益估算偏粗" else ""
        lastMark = if (lowSpeed) EstimateMark.LOWSPEED else EstimateMark.PLAIN
        stats = stats.copy(
            estimatedCount = stats.estimatedCount + 1,
            cachedCount = stats.cachedCount + cachedCount,
            totalSavedMs = totalSaved,
        )
        state = EstimateState(ranked, totalSaved, speed, nowMs, reason)
        return state
    }

    /** 非缓存章按收益降序、并列按下标升序排名；缓存章优先级保持 0，排在末尾。 */
    private fun rank(entries: List<EstimateEntry>): List<EstimateEntry> {
        val order = entries.filter { !it.cached }
            .sortedWith(compareByDescending<EstimateEntry> { it.savedMs }.thenBy { it.chapterIndex })
        val priorityOf = mutableMapOf<Int, Int>()
        order.forEachIndexed { slot, entry -> priorityOf[entry.chapterIndex] = slot + 1 }
        val rankedOrder = order.map { entry ->
            entry.copy(priority = priorityOf[entry.chapterIndex] ?: 0)
        }
        val cached = entries.filter { it.cached }.map { it.copy(priority = 0) }
        return rankedOrder + cached
    }

    private fun onReset(): EstimateState {
        stage = EstimateStage.Empty
        reason = ""
        lastMark = EstimateMark.PLAIN
        state = EstimateState(emptyList(), 0, 0, 0L, "")
        return state
    }
}
