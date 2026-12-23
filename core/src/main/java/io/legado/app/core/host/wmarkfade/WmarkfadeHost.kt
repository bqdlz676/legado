package io.legado.app.core.host.wmarkfade

import io.legado.app.core.host.wmarkfade.FadeSpec
import io.legado.app.core.host.wmarkfade.FadeState
import io.legado.app.core.host.wmarkfade.WmarkfadeEvent
import io.legado.app.core.host.wmarkfade.WmarkfadeMark
import io.legado.app.core.host.wmarkfade.WmarkfadeStage
import io.legado.app.core.host.wmarkfade.WmarkfadeStats

/**
 * 衰减状态机迁移器（纯 JVM 纯数据，可单测；不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① alpha 合法域 [0, 1000]：负值进 Failed，超 1000 钳到 1000 并计钳制。
 * - ② ratio 合法域 [0, 1000]：负值进 Failed，超 1000 钳到 1000 并计钳制。
 * - ③ 实际不透明度 = alpha × (1000 − ratio) / 1000，整数除法，分母常量非零。
 * - ④ 可读下限 120：opacity < 120 判低可读性，计 lowRead，落 Degraded。
 * - ⑤ 同参幂等，早退不改状态。
 * - ⑥ 四态 Ready / Degraded（钳制或低读数）/ Empty（未设全）/ Failed（reason 空串表正常，无 null 兜底）。
 */
class WmarkfadeHost {

    private companion object {

        /** 未设值哨兵：用 -1 占位，避免可空字段兜底。 */
        const val UNKNOWN = -1

        /** 千分比满量程。 */
        const val FULL = 1000

        /** 可读不透明度下限（判据④）。 */
        const val FLOOR = 120
    }

    /** 当前衰减快照（不可变，外部只读）。 */
    var state: FadeState = FadeState(
        spec = FadeSpec(0, 0),
        opacity = 0,
        belowFloor = false,
        lastEventMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: WmarkfadeStage = WmarkfadeStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，无 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WmarkfadeMark = WmarkfadeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WmarkfadeStats = WmarkfadeStats.Empty
        private set

    private var alpha: Int = 0; private var ratio: Int = 0
    private var alphaKnown: Boolean = false; private var ratioKnown: Boolean = false
    private var degraded: Boolean = false
    private var lastAlpha: Int = UNKNOWN; private var lastRatio: Int = UNKNOWN
    private var lastMs: Long = 0L

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: WmarkfadeEvent): FadeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WmarkfadeEvent.SetAlpha -> onSetAlpha(event.alpha, event.nowMs)
            is WmarkfadeEvent.SetRatio -> onSetRatio(event.ratio, event.nowMs)
            is WmarkfadeEvent.Reset -> onReset()
        }
    }

    private fun onSetAlpha(raw: Int, nowMs: Long): FadeState {
        if (stage is WmarkfadeStage.Failed) {
            return reject()
        }
        if (raw < 0) {
            fail("透明度为负：alpha=$raw")
            return state
        }
        if (lastAlpha == raw) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = WmarkfadeMark.IDEMPOTENT
            return publish()
        }
        val clamped = raw > FULL
        alpha = if (clamped) FULL else raw
        alphaKnown = true
        lastAlpha = raw
        lastMs = nowMs
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = WmarkfadeMark.CLAMPED
        } else {
            lastMark = WmarkfadeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        recompute()
        return publish()
    }

    private fun onSetRatio(raw: Int, nowMs: Long): FadeState {
        if (stage is WmarkfadeStage.Failed) {
            return reject()
        }
        if (raw < 0) {
            fail("距中心比为负：ratio=$raw")
            return state
        }
        if (lastRatio == raw) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = WmarkfadeMark.IDEMPOTENT
            return publish()
        }
        val clamped = raw > FULL
        ratio = if (clamped) FULL else raw
        ratioKnown = true
        lastRatio = raw
        lastMs = nowMs
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = WmarkfadeMark.CLAMPED
        } else {
            lastMark = WmarkfadeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        recompute()
        return publish()
    }

    /** 整数折算不透明度并判可读下限；分母 1000 为常量非零。 */
    private fun recompute() {
        if (!alphaKnown || !ratioKnown) {
            stage = WmarkfadeStage.Empty
            return
        }
        val scale = FULL - ratio
        val opacity = alpha * scale / FULL
        val below = opacity < FLOOR
        when {
            below -> {
                stage = WmarkfadeStage.Degraded
                lastMark = WmarkfadeMark.LOW_READ
                stats = stats.copy(lowReadCount = stats.lowReadCount + 1)
            }
            degraded -> {
                stage = WmarkfadeStage.Degraded
            }
            else -> {
                stage = WmarkfadeStage.Ready
                lastMark = WmarkfadeMark.PLAIN
            }
        }
        state = FadeState(
            spec = FadeSpec(alpha, ratio),
            opacity = opacity,
            belowFloor = below,
            lastEventMs = lastMs,
        )
    }

    private fun onReset(): FadeState {
        alpha = 0
        ratio = 0
        alphaKnown = false
        ratioKnown = false
        degraded = false
        lastAlpha = UNKNOWN
        lastRatio = UNKNOWN
        lastMs = 0L
        reason = ""
        lastMark = WmarkfadeMark.PLAIN
        stage = WmarkfadeStage.Empty
        state = FadeState(FadeSpec(0, 0), 0, false, 0L)
        return publish()
    }

    private fun reject(): FadeState {
        lastMark = WmarkfadeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = WmarkfadeStage.Failed
        lastMark = WmarkfadeMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): FadeState = state
}
