package io.legado.app.ui.map.fallback

import io.legado.app.core.port.ClockPort
import io.legado.app.core.port.LogPort

/** 自动兜底轻提示固定文案（MAP-INK-01 口径）。 */
const val FALLBACK_PROMPT_AUTO = "已切水墨图，正在重试 3D"

/** 用户主动水墨模式提示文案。 */
const val FALLBACK_PROMPT_USER = "当前为水墨图模式"

/** 重试次数用尽后的保持可读文案。 */
const val FALLBACK_PROMPT_EXHAUSTED = "水墨图已保持可读，3D 暂不可用"

/**
 * 地图 2D 水墨兜底状态机（纯 JVM，零 Compose / Android 类型）。
 *
 * 职责闭环：
 *  1. [evaluate] 探活后端；不可用切 [MapFallbackState.INK_FALLBACK] 并按退避排队重试；
 *  2. 后端恢复后自动回 [MapFallbackState.NORMAL]，只对自动兜底段生效，不踢用户手动选择；
 *  3. 连续失败超过档位上限 → 保持水墨可读（kill switch），不再自动排队；
 *  4. 探活抛错按不可用收口，记日志并计入异常观测，不向上抛、不留空白态。
 *
 * 边界：不接真实 GL 链路；不碰 SandboxScreen / LiteratureScene 主渲染；
 * 水墨图同时是用户可选正式模式，自动兜底与手动选择分源记账。
 */
class MapFallbackController(
    private val probe: BackendProbe,
    private val scheduler: FallbackRetryScheduler,
    private val clock: ClockPort,
    private val logger: LogPort,
    private val backoff: FallbackBackoff = FallbackBackoff.DEFAULT,
) {

    private val metrics = MapFallbackMetrics()

    private var state: MapFallbackState = MapFallbackState.NORMAL
    private var source: MapFallbackSource = MapFallbackSource.AUTO
    private var attempt: Int = 0
    private var exhausted: Boolean = false
    private var pendingScheduled: Boolean = false
    private var enteredAtMillis: Long = 0L

    /** 当前状态只读快照；渲染层只读本件，不回写状态机。 */
    fun snapshot(): MapFallbackSnapshot = MapFallbackSnapshot(
        state = state,
        source = source,
        retryAttempt = attempt,
        exhausted = exhausted,
        enteredAtMillis = enteredAtMillis,
        message = currentMessage(),
    )

    /** 当前可观测计数快照。 */
    fun metrics(): MapFallbackMetricsSnapshot = metrics.snapshot()

    /**
     * 主动探活入口：壳层每帧或交互后调用；纯判定，不抛异常。
     * 重复探活幂等：NORMAL 且后端在位时不产生副作用。
     */
    fun evaluate() {
        val status = runCatching { probe.probe() }.getOrElse { throwable ->
            metrics.recordException()
            logger.log(
                LogPort.Level.ERROR,
                TAG,
                "后端探活抛错，按不可用收口：${throwable.message ?: throwable.javaClass.simpleName}",
            )
            BackendStatus.UNAVAILABLE
        }
        metrics.recordProbe()
        when (status) {
            BackendStatus.AVAILABLE -> onAvailable()
            BackendStatus.UNAVAILABLE -> onUnavailable()
        }
    }

    /**
     * 用户手动切到水墨图正式模式（与自动兜底语义分开）。
     * 进入后取消自动重试排队；手动模式下探活不把用户踢回 3D。
     */
    fun enterUserInkMode() {
        source = MapFallbackSource.USER_SELECTED
        if (state == MapFallbackState.NORMAL) {
            state = MapFallbackState.INK_FALLBACK
            enteredAtMillis = clock.nowMillis()
        }
        exhausted = false
        scheduler.cancelPending()
        pendingScheduled = false
        logger.log(LogPort.Level.INFO, TAG, "用户主动进入水墨图模式")
    }

    /** 用户手动退出水墨图，回到 3D 主场景；退出后立即探活一次。 */
    fun exitUserInkMode() {
        source = MapFallbackSource.AUTO
        state = MapFallbackState.NORMAL
        attempt = 0
        exhausted = false
        enteredAtMillis = 0L
        scheduler.cancelPending()
        pendingScheduled = false
        evaluate()
    }

    /**
     * 退避到点后的重试动作（调度端口回调）。
     * 临时置 [MapFallbackState.RETRYING] 再走一次探活；结果由 [onAvailable] / [onUnavailable] 收口。
     */
    internal fun onRetryTimer() {
        if (pendingScheduled) {
            pendingScheduled = false
        }
        if (state == MapFallbackState.NORMAL) return
        state = MapFallbackState.RETRYING
        evaluate()
    }

    private fun onAvailable() {
        if (state == MapFallbackState.NORMAL) return
        if (source == MapFallbackSource.AUTO) {
            state = MapFallbackState.NORMAL
            attempt = 0
            exhausted = false
            enteredAtMillis = 0L
            scheduler.cancelPending()
            pendingScheduled = false
            metrics.recordRecovery()
            logger.log(LogPort.Level.INFO, TAG, "后端恢复，自动回到 3D")
        }
    }

    private fun onUnavailable() {
        // 每次探活失败都计入 failureCount（连触发兜底那一次）；连续失败段由 recordTrigger 清零重算。
        metrics.recordFailure()
        if (state == MapFallbackState.NORMAL) {
            state = MapFallbackState.INK_FALLBACK
            source = MapFallbackSource.AUTO
            attempt = 0
            exhausted = false
            enteredAtMillis = clock.nowMillis()
            metrics.recordTrigger()
            logger.log(LogPort.Level.WARN, TAG, "后端不可用，切入 2D 水墨兜底")
            scheduleNextRetry(retryIndex = 1)
            return
        }
        // RETRYING 探活仍不可用：收口回水墨兜底态，否则状态机停在 RETRYING，快照与文案失真。
        state = MapFallbackState.INK_FALLBACK
        if (source == MapFallbackSource.USER_SELECTED) return
        if (exhausted) return
        attempt += 1
        if (attempt >= backoff.maxAttempts) {
            exhausted = true
            scheduler.cancelPending()
            pendingScheduled = false
            logger.log(LogPort.Level.WARN, TAG, "自动重试次数用尽，保持水墨可读")
        } else {
            scheduleNextRetry(retryIndex = attempt + 1)
        }
    }

    private fun scheduleNextRetry(retryIndex: Int) {
        if (pendingScheduled || exhausted) return
        scheduler.scheduleRetry(backoff.delayFor(retryIndex)) { onRetryTimer() }
        pendingScheduled = true
    }

    private fun currentMessage(): String = when {
        state == MapFallbackState.NORMAL -> ""
        source == MapFallbackSource.USER_SELECTED -> FALLBACK_PROMPT_USER
        exhausted -> FALLBACK_PROMPT_EXHAUSTED
        else -> FALLBACK_PROMPT_AUTO
    }

    private companion object {
        const val TAG = "MapFallback"
    }
}
