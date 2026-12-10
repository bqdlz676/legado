package io.legado.app.core.host.detailstage

/**
 * 阶段机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① retryCount 每次失败 +1，成功收口后清零。
 * - ② backoffMs = 基础退避 × 2^(重试次数-1)，封顶 [MAX_BACKOFF_MS]。
 * - ③ nextRetryAtMs = 失败时刻 + backoffMs；未到点 Retry 被挡回。
 * - ④ 成功收口按 degraded 标记进 Ready / Degraded。
 * - ⑤ 空结果收口进 Empty。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，Failed 自带非空原因。
 *
 * Host 不取系统时钟、不碰平台类型；退避用 Long 位移与封顶，不出现浮点误差。
 */
class DetailstageHost {

    private companion object {
        /** 基础退避毫秒（判据②）。 */
        const val BASE_BACKOFF_MS = 800L

        /** 退避封顶毫秒（判据②）。 */
        const val MAX_BACKOFF_MS = 10000L
    }

    /** 当前阶段快照（不可变，外部只读）；变更只能经 dispatch 写入，避免快照被旁路改乱。 */
    var state: StageSnapshot = StageSnapshot(
        phase = StagePhase.Idle,
        stage = DetailstageStage.Empty,
        retryCount = 0,
        backoffMs = 0L,
        nextRetryAtMs = 0L,
    )
        private set

    /** 宿主显式四态：Ready/Degraded/Empty/Failed 落位固定，渲染层按态取弱化提示，不反推快照字段。 */
    val stage: DetailstageStage
        get() = state.stage

    /** 最近一次事件的处置标记；标记与阶段分开，便于壳层按事件类型单独打点而不依赖当前阶段。 */
    var lastMark: DetailstageMark = DetailstageMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DetailstageStats = DetailstageStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: DetailstageEvent): StageSnapshot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DetailstageEvent.StartLoad -> onStartLoad(event.nowMs)
            is DetailstageEvent.Succeed -> onSucceed(event.nowMs, event.degraded)
            is DetailstageEvent.SucceedEmpty -> onSucceedEmpty(event.nowMs)
            is DetailstageEvent.Fail -> onFail(event.nowMs, event.reason)
            is DetailstageEvent.Retry -> onRetry(event.nowMs)
            is DetailstageEvent.Reset -> onReset()
        }
    }

    private fun onStartLoad(nowMs: Long): StageSnapshot {
        if (state.stage is DetailstageStage.Failed) {
            return reject()
        }
        if (nowMs < 0L) {
            return reject()
        }
        state = state.copy(phase = StagePhase.Loading)
        lastMark = DetailstageMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onSucceed(nowMs: Long, degraded: Boolean): StageSnapshot {
        if (state.stage is DetailstageStage.Failed) {
            return reject()
        }
        if (nowMs < 0L) {
            return reject()
        }
        val settled = if (degraded) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            lastMark = DetailstageMark.DEGRADED
            DetailstageStage.Degraded
        } else {
            lastMark = DetailstageMark.PLAIN
            DetailstageStage.Ready
        }
        state = StageSnapshot(
            phase = StagePhase.Idle,
            stage = settled,
            retryCount = 0,
            backoffMs = 0L,
            nextRetryAtMs = 0L,
        )
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onSucceedEmpty(nowMs: Long): StageSnapshot {
        if (state.stage is DetailstageStage.Failed) {
            return reject()
        }
        if (nowMs < 0L) {
            return reject()
        }
        state = StageSnapshot(
            phase = StagePhase.Idle,
            stage = DetailstageStage.Empty,
            retryCount = 0,
            backoffMs = 0L,
            nextRetryAtMs = 0L,
        )
        lastMark = DetailstageMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onFail(nowMs: Long, reason: String): StageSnapshot {
        if (reason.isBlank()) {
            fail("原因缺失")
            return state
        }
        if (nowMs < 0L) {
            return reject()
        }
        val nextRetry = state.retryCount + 1
        val backoff = backoffFor(nextRetry)
        state = StageSnapshot(
            phase = StagePhase.Idle,
            stage = DetailstageStage.Failed(reason),
            retryCount = nextRetry,
            backoffMs = backoff,
            nextRetryAtMs = nowMs + backoff,
        )
        lastMark = DetailstageMark.INVALID
        stats = stats.copy(
            failureCount = stats.failureCount + 1,
            invalidCount = stats.invalidCount + 1,
        )
        return state
    }

    private fun onRetry(nowMs: Long): StageSnapshot {
        if (state.stage !is DetailstageStage.Failed) {
            return reject()
        }
        if (nowMs < 0L) {
            return reject()
        }
        if (nowMs < state.nextRetryAtMs) {
            return reject()
        }
        // 重试脱离 Failed 相位：阶段回到空态占位，Loading 相位由 phase 表达，
        // 否则后续 Succeed 仍会被 Failed 守卫挡回（见 succeed clears accumulated retry）。
        state = state.copy(
            phase = StagePhase.Loading,
            stage = DetailstageStage.Empty,
            backoffMs = 0L,
            nextRetryAtMs = 0L,
        )
        lastMark = DetailstageMark.RETRIED
        stats = stats.copy(
            retryCount = stats.retryCount + 1,
            successCount = stats.successCount + 1,
        )
        return state
    }

    private fun onReset(): StageSnapshot {
        state = StageSnapshot(
            phase = StagePhase.Idle,
            stage = DetailstageStage.Empty,
            retryCount = 0,
            backoffMs = 0L,
            nextRetryAtMs = 0L,
        )
        lastMark = DetailstageMark.PLAIN
        return state
    }

    /** 退避毫秒：基础值按重试次数翻倍，超过封顶即截断（判据②）。 */
    private fun backoffFor(retry: Int): Long {
        val shift = (retry - 1).coerceAtLeast(0)
        val doubled = BASE_BACKOFF_MS shl shift
        return if (doubled > MAX_BACKOFF_MS || doubled < BASE_BACKOFF_MS) {
            MAX_BACKOFF_MS
        } else {
            doubled
        }
    }

    private fun reject(): StageSnapshot {
        lastMark = DetailstageMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return state
    }

    private fun fail(reasonText: String) {
        state = state.copy(stage = DetailstageStage.Failed(reasonText))
        lastMark = DetailstageMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
