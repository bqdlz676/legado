package io.legado.app.core.host.inktrace

import io.legado.app.core.host.inktrace.InktraceEvent
import io.legado.app.core.host.inktrace.InktraceMark
import io.legado.app.core.host.inktrace.InktraceStage
import io.legado.app.core.host.inktrace.InktraceStats
import io.legado.app.core.host.inktrace.TraceSpec
import io.legado.app.core.host.inktrace.TraceState

/**
 * 墨痕状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，痕长 / 墨淡钳制、
 * 余韵折算与断续判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① traceLengthMm 钳到 [5, 200]，越界计 clamped。
 * - ② inkPale 钳到 [0, 1]，越界计 clamped。
 * - ③ afterglow = min(1, traceLengthMm / 200 × 0.5 + (1 - inkPale) × 0.5)，钳到 [0, 1]。
 * - ④ afterglow < 0.2 时 broken=true，计 broken。
 * - ⑤ 同 length+pale 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / broken）/ Empty（未设痕长）/ Failed。
 */
class InktraceHost {

    private companion object {
        /** 痕长下限（判据①）。 */
        const val LENGTH_MIN = 5f

        /** 痕长上限（判据①）。 */
        const val LENGTH_MAX = 200f

        /** 墨淡下限（判据②）。 */
        const val PALE_MIN = 0f

        /** 墨淡上限（判据②）。 */
        const val PALE_MAX = 1f

        /** 痕长折算权重（判据③）。 */
        const val LENGTH_WEIGHT = 0.5f

        /** 墨浓折算权重：1 - inkPale（判据③）。 */
        const val PALE_WEIGHT = 0.5f

        /** 痕长基准：200mm 时长度比为 1（判据③）。 */
        const val LENGTH_BASE = 200f

        /** 余韵下限（判据③）。 */
        const val AFTERGLOW_MIN = 0f

        /** 余韵上限（判据③）。 */
        const val AFTERGLOW_MAX = 1f

        /** 断续阈值：余韵严格小于该值判断为断续（判据④）。 */
        const val BROKEN_THRESHOLD = 0.2f
    }

    /** 当前墨痕快照（不可变，外部只读）。 */
    var state: TraceState = TraceState(
        spec = TraceSpec(traceLengthMm = 0f, inkPale = 0f),
        afterglow = 0f,
        broken = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InktraceStage = InktraceStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InktraceMark = InktraceMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InktraceStats = InktraceStats.Empty
        private set

    /** 当前痕长（已钳制）。 */
    private var traceLengthMm: Float = 0f

    /** 当前墨淡（已钳制）。 */
    private var inkPale: Float = 0f

    /** 是否已设痕长（判据⑥ Empty 口径）。 */
    private var lengthKnown: Boolean = false

    /** 当前断续标记（快照回读）。 */
    private var broken: Boolean = false

    /** 当前余韵（快照回读）。 */
    private var afterglow: Float = 0f

    /** 上一条原始痕长；用于判据⑤幂等比对。 */
    private var rawLength: Float? = null

    /** 上一条原始墨淡；用于判据⑤幂等比对。 */
    private var rawPale: Float? = null

    /** 降级置位：发生过 clamped / broken 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InktraceEvent): TraceState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InktraceEvent.SetLength -> onSetLength(event.l)
            is InktraceEvent.SetPale -> onSetPale(event.p)
            InktraceEvent.Reset -> onReset()
        }
    }

    private fun onSetLength(l: Float): TraceState {
        if (stage == InktraceStage.Failed) {
            return reject()
        }
        if (l.isNaN() || l.isInfinite()) {
            fail("痕长非有限值：$l")
            return state
        }
        lengthKnown = true

        // 判据⑤：连续同痕长同墨淡幂等，早退不改状态，避免重复累加断续 / 钳制计数。
        val idempotent = rawLength != null && rawLength == l && rawPale != null && rawPale == inkPale
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InktraceMark.IDEMPOTENT
            return publish()
        }

        val clamped = l < LENGTH_MIN || l > LENGTH_MAX
        traceLengthMm = l.coerceIn(LENGTH_MIN, LENGTH_MAX)
        rawLength = l
        rawPale = inkPale

        recomputeAfterglow()
        broken = afterglow < BROKEN_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InktraceMark.CLAMPED
            }
            broken -> {
                degraded = true
                stats = stats.copy(brokenCount = stats.brokenCount + 1)
                lastMark = InktraceMark.BROKEN
            }
            else -> lastMark = InktraceMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPale(p: Float): TraceState {
        if (stage == InktraceStage.Failed) {
            return reject()
        }
        // 判据⑥：未设痕长时墨淡上报被拒，快照保持 Empty。
        if (!lengthKnown) {
            return reject()
        }
        if (p.isNaN() || p.isInfinite()) {
            fail("墨淡非有限值：$p")
            return state
        }

        // 判据⑤：连续同墨淡同痕长幂等，早退不改状态。
        val idempotent = rawLength != null && rawLength == traceLengthMm && rawPale != null && rawPale == p
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InktraceMark.IDEMPOTENT
            return publish()
        }

        val clamped = p < PALE_MIN || p > PALE_MAX
        inkPale = p.coerceIn(PALE_MIN, PALE_MAX)
        rawPale = p

        recomputeAfterglow()
        broken = afterglow < BROKEN_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InktraceMark.CLAMPED
            }
            broken -> {
                degraded = true
                stats = stats.copy(brokenCount = stats.brokenCount + 1)
                lastMark = InktraceMark.BROKEN
            }
            else -> lastMark = InktraceMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): TraceState {
        traceLengthMm = 0f
        inkPale = 0f
        lengthKnown = false
        broken = false
        afterglow = 0f
        rawLength = null
        rawPale = null
        degraded = false
        stage = InktraceStage.Empty
        reason = null
        lastMark = InktraceMark.PLAIN
        return publish()
    }

    /** 判据③：余韵 = min(1, 痕长/200×0.5 + (1 - 墨淡)×0.5)，再钳到 [0, 1]。 */
    private fun recomputeAfterglow() {
        val lengthPart = traceLengthMm / LENGTH_BASE * LENGTH_WEIGHT
        val palePart = (1f - inkPale) * PALE_WEIGHT
        val rawValue = lengthPart + palePart
        afterglow = rawValue.coerceIn(AFTERGLOW_MIN, AFTERGLOW_MAX)
    }

    private fun refreshStage() {
        if (stage == InktraceStage.Failed) {
            return
        }
        stage = when {
            !lengthKnown -> InktraceStage.Empty
            degraded -> InktraceStage.Degraded
            else -> InktraceStage.Ready
        }
    }

    private fun reject(): TraceState {
        lastMark = InktraceMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InktraceStage.Failed
        lastMark = InktraceMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): TraceState {
        state = TraceState(
            spec = TraceSpec(traceLengthMm = traceLengthMm, inkPale = inkPale),
            afterglow = afterglow,
            broken = broken,
        )
        return state
    }
}
