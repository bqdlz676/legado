package io.legado.app.core.host.inkstain

import io.legado.app.core.host.inkstain.InkstainEvent
import io.legado.app.core.host.inkstain.InkstainMark
import io.legado.app.core.host.inkstain.InkstainStage
import io.legado.app.core.host.inkstain.InkstainStats
import io.legado.app.core.host.inkstain.StainSpec
import io.legado.app.core.host.inkstain.StainState
import kotlin.math.min

/**
 * 纸上墨渍状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，墨点半径与吸墨性钳制、
 * 扩散折算与透背判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① dropRadiusMm 钳到 [0.2, 8]，越界计 clamped。
 * - ② absorb 钳到 [0, 1]，越界计 clamped。
 * - ③ spread = min(1, dropRadiusMm × (1 + absorb) / 8)，钳到 [0, 1]。
 * - ④ dropRadiusMm × (1 + absorb) > 5 时 bleedThrough=true，计 bleedThrough。
 * - ⑤ 同 drop+absorb 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / bleedThrough）/ Empty（未设墨点）/ Failed。
 */
class InkstainHost {

    private companion object {
        /** 墨点半径下限（判据①）。 */
        const val DROP_MIN = 0.2f

        /** 墨点半径上限（判据①）。 */
        const val DROP_MAX = 8f

        /** 吸墨性下限（判据②）。 */
        const val ABSORB_MIN = 0f

        /** 吸墨性上限（判据②）。 */
        const val ABSORB_MAX = 1f

        /** 扩散半径归一化分母（判据③）。 */
        const val SPREAD_DIVISOR = 8f

        /** 扩散半径上限（判据③）。 */
        const val SPREAD_MAX = 1f

        /** 透背墨量阈值：半径 × (1 + 吸墨性) 高于该值判透背（判据④）。 */
        const val BLEED_THRESHOLD = 5f
    }

    /** 当前墨渍快照（不可变，外部只读）。 */
    var state: StainState = StainState(
        spec = StainSpec(dropRadiusMm = 0f, absorb = 0f),
        spread = 0f,
        bleedThrough = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkstainStage = InkstainStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkstainMark = InkstainMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkstainStats = InkstainStats.Empty
        private set

    /** 当前墨点半径（已钳制）。 */
    private var dropRadiusMm: Float = 0f

    /** 当前吸墨性（已钳制）。 */
    private var absorb: Float = 0f

    /** 是否已设墨点（判据⑥ Empty 口径）。 */
    private var dropKnown: Boolean = false

    /** 是否已设吸墨性；未设前透背标记不按默认 0 误判（次维齐套守卫）。 */
    private var absorbKnown: Boolean = false

    /** 当前透背标志（快照回读）。 */
    private var bleedThrough: Boolean = false

    /** 当前扩散半径（快照回读）。 */
    private var spread: Float = 0f

    /** 上一条原始墨点半径；用于判据⑤幂等比对。 */
    private var rawDrop: Float? = null

    /** 上一条原始吸墨性；用于判据⑤幂等比对。 */
    private var rawAbsorb: Float? = null

    /** 降级置位：发生过 clamped / bleedThrough 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkstainEvent): StainState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkstainEvent.SetDrop -> onSetDrop(event.r)
            is InkstainEvent.SetAbsorb -> onSetAbsorb(event.a)
            InkstainEvent.Reset -> onReset()
        }
    }

    private fun onSetDrop(r: Float): StainState {
        if (stage == InkstainStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("墨点半径非有限值：$r")
            return state
        }
        dropKnown = true

        // 判据⑤：连续同半径同吸墨性幂等；守卫按本维 raw 入参 + 另一维未设或相等判定，
        // 幂等不抢先于钳制 / 透背判定，IDEMPOTENT 不顶掉 CLAMPED / BLEED_THROUGH。
        val idempotent = rawDrop != null && rawDrop == r && (rawAbsorb == null || rawAbsorb == absorb)

        val clamped = r < DROP_MIN || r > DROP_MAX
        dropRadiusMm = r.coerceIn(DROP_MIN, DROP_MAX)
        rawDrop = r

        recomputeSpread()
        // 判据④：吸墨性维未上报时不按默认零值判透背；齐套后按 false→true 跃迁落账一次。
        val wasBleed = bleedThrough
        val bleedNow = absorbKnown && dropRadiusMm * (1f + absorb) > BLEED_THRESHOLD
        bleedThrough = bleedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkstainMark.CLAMPED
            }
            bleedNow -> {
                degraded = true
                if (!wasBleed) {
                    stats = stats.copy(bleedThroughCount = stats.bleedThroughCount + 1)
                }
                lastMark = InkstainMark.BLEED_THROUGH
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkstainMark.IDEMPOTENT
            }
            else -> lastMark = InkstainMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetAbsorb(a: Float): StainState {
        if (stage == InkstainStage.Failed) {
            return reject()
        }
        // 判据⑥：未设墨点时吸墨性动作被拒，快照保持 Empty。
        if (!dropKnown) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("吸墨性非有限值：$a")
            return state
        }

        // 判据⑤：连续同吸墨性同半径幂等；守卫按本维 raw 入参 + 另一维未设或相等判定。
        val idempotent = rawAbsorb != null && rawAbsorb == a && (rawDrop == null || rawDrop == dropRadiusMm)

        val clamped = a < ABSORB_MIN || a > ABSORB_MAX
        absorb = a.coerceIn(ABSORB_MIN, ABSORB_MAX)
        absorbKnown = true
        rawAbsorb = a

        recomputeSpread()
        val wasBleed = bleedThrough
        val bleedNow = dropRadiusMm * (1f + absorb) > BLEED_THRESHOLD
        bleedThrough = bleedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkstainMark.CLAMPED
            }
            bleedNow -> {
                degraded = true
                if (!wasBleed) {
                    stats = stats.copy(bleedThroughCount = stats.bleedThroughCount + 1)
                }
                lastMark = InkstainMark.BLEED_THROUGH
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkstainMark.IDEMPOTENT
            }
            else -> lastMark = InkstainMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): StainState {
        dropRadiusMm = 0f
        absorb = 0f
        dropKnown = false
        absorbKnown = false
        bleedThrough = false
        spread = 0f
        rawDrop = null
        rawAbsorb = null
        degraded = false
        stage = InkstainStage.Empty
        reason = null
        lastMark = InkstainMark.PLAIN
        return publish()
    }

    /** 判据③：扩散半径 = min(1, 半径 × (1 + 吸墨性) / 8)，再钳到 [0, 1]。 */
    private fun recomputeSpread() {
        val raw = dropRadiusMm * (1f + absorb) / SPREAD_DIVISOR
        spread = min(SPREAD_MAX, raw.coerceIn(0f, SPREAD_MAX))
    }

    private fun refreshStage() {
        if (stage == InkstainStage.Failed) {
            return
        }
        stage = when {
            !dropKnown -> InkstainStage.Empty
            degraded -> InkstainStage.Degraded
            else -> InkstainStage.Ready
        }
    }

    private fun reject(): StainState {
        lastMark = InkstainMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkstainStage.Failed
        lastMark = InkstainMark.INVALID
    }

    private fun publish(): StainState {
        state = StainState(
            spec = StainSpec(dropRadiusMm = dropRadiusMm, absorb = absorb),
            spread = spread,
            bleedThrough = bleedThrough,
        )
        return state
    }
}
