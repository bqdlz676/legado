package io.legado.app.core.host.bleedstop

/**
 * 定型状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，进度折算、当前半径、
 * 定型闸门与剩余毫秒收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟（nowMs 由入参传入）、不碰平台类型，全程整数 / Long，除法除数先判零）。
 *
 * 迁移要点（对应派单判据）：
 * - ① nowMs 只取调用方入参，Host 不读系统时钟。
 * - ② Begin 总时长必须大于 0，否则进 Failed。
 * - ③ 最大半径随进度线性折算，进度钳到 [0, 总时长]。
 * - ④ 已吸收时长为负钳到 0，早于起始戳记时钟倒退。
 * - ⑤ radius = 最大半径 × 进度 / 总时长（整数下取整）。
 * - ⑥ 已过 800ms 阈或已达总时长即定型；定型后剩余毫秒恒 0；Ready / Degraded / Empty / Failed。
 */
class BleedstopHost {

    private companion object {
        /** 定型时间闸门（毫秒，判据⑥）。 */
        const val SETTLE_MS = 800L

        /** 总时长下限：必须大于 0（判据②）。 */
        const val TOTAL_MIN = 0L

        /** 起始戳默认值（判据⑥ Empty 口径）。 */
        const val START_DEFAULT = 0L

        /** 总时长默认值（判据⑥ Empty 口径）。 */
        const val TOTAL_DEFAULT = 0L

        /** 最大半径默认值（判据⑥ Empty 口径）。 */
        const val RADIUS_DEFAULT = 0
    }

    /** 当前定型快照（不可变，外部只读）。 */
    var state: StopState = StopState(
        spec = StopSpec(startMs = START_DEFAULT, totalMs = TOTAL_DEFAULT, maxRadius = RADIUS_DEFAULT),
        nowMs = START_DEFAULT,
        elapsedMs = 0L,
        radius = RADIUS_DEFAULT,
        settled = false,
        remainingMs = TOTAL_DEFAULT,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: StopStage = StopStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StopMark = StopMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: StopStats = StopStats.Empty
        private set

    /** 是否已开始一段吸收（判据⑥ Empty 口径）。 */
    private var begun: Boolean = false

    /** 吸收起始毫秒戳（入参回读）。 */
    private var startMs: Long = START_DEFAULT

    /** 吸收总时长毫秒（入参回读）。 */
    private var totalMs: Long = TOTAL_DEFAULT

    /** 完全定型最大半径（入参回读）。 */
    private var maxRadius: Int = RADIUS_DEFAULT

    /** 当前已吸收时长（快照回读）。 */
    private var elapsedMs: Long = 0L

    /** 当前半径（快照回读）。 */
    private var radius: Int = RADIUS_DEFAULT

    /** 当前定型标记（快照回读）。 */
    private var settled: Boolean = false

    /** 当前剩余毫秒（快照回读）。 */
    private var remainingMs: Long = TOTAL_DEFAULT

    /** 上一条观测毫秒戳；用于判据幂等比对。 */
    private var lastNow: Long? = null

    /** 降级置位：出现过时钟倒退即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: StopEvent): StopState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StopEvent.Begin -> onBegin(event.startMs, event.totalMs, event.maxRadius)
            is StopEvent.Observe -> onObserve(event.nowMs)
            is StopEvent.Invalidate -> onInvalidate(event.reason)
            StopEvent.Reset -> onReset()
        }
    }

    private fun onBegin(start: Long, total: Long, max: Int): StopState {
        if (stage == StopStage.Failed) {
            return reject()
        }
        // 判据②：总时长非正数无法折算进度，直接进 Failed。
        if (total <= TOTAL_MIN) {
            reason = "吸收总时长必须大于 0：$total"
            stage = StopStage.Failed
            lastMark = StopMark.INVALID
            return publish()
        }

        startMs = start
        totalMs = total
        maxRadius = max
        begun = true
        elapsedMs = 0L
        radius = 0
        settled = false
        remainingMs = totalMs
        lastNow = null
        stage = StopStage.Ready
        lastMark = StopMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        return publish()
    }

    private fun onObserve(now: Long): StopState {
        if (stage == StopStage.Failed) {
            return reject()
        }
        if (!begun) {
            return reject()
        }

        // 判据④：观测戳早于起始戳记时钟倒退，不改半径与定型态。
        val elapsed = now - startMs
        if (elapsed < 0L) {
            degraded = true
            stats = stats.copy(backwardCount = stats.backwardCount + 1)
            lastMark = StopMark.CLOCK_BACKWARD
            refreshStage()
            return publish()
        }

        val idempotent = lastNow != null && lastNow == now
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = StopMark.IDEMPOTENT
            return publish()
        }

        lastNow = now
        elapsedMs = elapsed
        val progress = elapsed.coerceIn(0L, totalMs)
        // 判据⑤：总时长已在 Begin 判过大于 0，这里再兜底一次除数。
        radius = if (totalMs > 0L) {
            (maxRadius.toLong() * progress / totalMs).toInt()
        } else {
            RADIUS_DEFAULT
        }
        settled = elapsed >= SETTLE_MS || elapsed >= totalMs
        remainingMs = if (settled) 0L else totalMs - elapsed

        when {
            settled -> {
                stats = stats.copy(settledCount = stats.settledCount + 1)
                lastMark = StopMark.SETTLED
            }
            else -> lastMark = StopMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onInvalidate(reasonText: String): StopState {
        reason = reasonText
        stage = StopStage.Failed
        lastMark = StopMark.INVALID
        return publish()
    }

    private fun onReset(): StopState {
        begun = false
        startMs = START_DEFAULT
        totalMs = TOTAL_DEFAULT
        maxRadius = RADIUS_DEFAULT
        elapsedMs = 0L
        radius = RADIUS_DEFAULT
        settled = false
        remainingMs = TOTAL_DEFAULT
        lastNow = null
        degraded = false
        reason = ""
        stage = StopStage.Empty
        lastMark = StopMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == StopStage.Failed) {
            return
        }
        stage = when {
            !begun -> StopStage.Empty
            degraded -> StopStage.Degraded
            else -> StopStage.Ready
        }
    }

    private fun reject(): StopState {
        lastMark = StopMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): StopState {
        state = StopState(
            spec = StopSpec(startMs = startMs, totalMs = totalMs, maxRadius = maxRadius),
            nowMs = lastNow ?: START_DEFAULT,
            elapsedMs = elapsedMs,
            radius = radius,
            settled = settled,
            remainingMs = remainingMs,
        )
        return state
    }
}
