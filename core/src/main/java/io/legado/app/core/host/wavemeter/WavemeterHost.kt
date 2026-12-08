package io.legado.app.core.host.wavemeter

/**
 * 帧预算核算状态机（纯 JVM，可单测；不读系统钟）。
 * 逐帧喂入间隔（毫秒）：超过预算阈值即计一次掉帧并置超预算；
 * 同时累计最大间隔；无任何数据时走 Empty，不伪造零结论。
 */
class WavemeterHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: MeterState = MeterState(frames = 0, dropped = 0, maxIntervalMs = 0L, overBudget = false, configured = false)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: MeterStage = MeterStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: MeterMark = MeterMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WavemeterStats = WavemeterStats.Empty
        private set

    private var budgetMs: Long? = null
    private var frames: Int = 0
    private var dropped: Int = 0
    private var maxIntervalMs: Long = 0L
    private var overBudget: Boolean = false

    /**
     * 事件入口。
     * 为什么事件分派收口在本方法：四态迁移与累计计数只随本入口推进，外部不就地改帧记录，
     * 保证同一序列重放的掉帧与最大间隔可复算，Failed 落定后不被常规事件覆盖。
     */
    fun dispatch(event: MeterEvent): MeterState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is MeterEvent.Define -> onDefine(event.budgetMs)
            is MeterEvent.Feed -> onFeed(event.intervalMs)
            is MeterEvent.Close -> onClose()
            MeterEvent.Reset -> onReset()
        }
    }

    private fun onDefine(budgetMs: Long): MeterState {
        if (budgetMs <= 0L) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = MeterMark.INVALID
            lastHint = "non-positive-budget"
            stage = MeterStage.Failed
            reason = "budget must be positive"
            return state
        }
        this.budgetMs = budgetMs
        reason = null
        lastMark = MeterMark.PLAIN
        lastHint = null
        pushState()
        refreshStage()
        return state
    }

    private fun onFeed(intervalMs: Long): MeterState {
        val budget = budgetMs
        if (budget == null) {
            lastMark = MeterMark.OFF
            lastHint = "no-budget"
            return state
        }
        if (intervalMs < 0L) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = MeterMark.INVALID
            lastHint = "negative-interval"
            stage = MeterStage.Failed
            reason = "frame interval must be non-negative"
            return state
        }
        frames += 1
        if (intervalMs > budget) {
            dropped += 1
            overBudget = true
            stats = stats.copy(droppedCount = stats.droppedCount + 1, overCount = stats.overCount + 1)
            lastMark = MeterMark.OVER
            lastHint = "over-budget"
        } else {
            lastMark = MeterMark.PLAIN
        }
        if (intervalMs > maxIntervalMs) maxIntervalMs = intervalMs
        stats = stats.copy(feedCount = stats.feedCount + 1)
        pushState()
        refreshStage()
        return state
    }

    private fun onClose(): MeterState {
        if (frames == 0) {
            lastMark = MeterMark.EMPTY
            lastHint = "no-frames"
            return state
        }
        lastMark = MeterMark.PLAIN
        pushState()
        refreshStage()
        return state
    }

    private fun onReset(): MeterState {
        budgetMs = null
        frames = 0
        dropped = 0
        maxIntervalMs = 0L
        overBudget = false
        state = MeterState(frames = 0, dropped = 0, maxIntervalMs = 0L, overBudget = false, configured = false)
        stage = MeterStage.Empty
        reason = null
        lastMark = MeterMark.PLAIN
        lastHint = null
        return state
    }

    private fun pushState() {
        state = MeterState(
            frames = frames,
            dropped = dropped,
            maxIntervalMs = maxIntervalMs,
            overBudget = overBudget,
            configured = budgetMs != null,
        )
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == MeterStage.Failed) return
        stage = when {
            budgetMs == null -> MeterStage.Empty
            overBudget -> MeterStage.Degraded
            else -> MeterStage.Ready
        }
    }
}
