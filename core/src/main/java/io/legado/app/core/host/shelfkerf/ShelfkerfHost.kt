package io.legado.app.core.host.shelfkerf

import io.legado.app.core.host.shelfkerf.KerfSpec
import io.legado.app.core.host.shelfkerf.KerfState
import io.legado.app.core.host.shelfkerf.ShelfkerfEvent
import io.legado.app.core.host.shelfkerf.ShelfkerfMark
import io.legado.app.core.host.shelfkerf.ShelfkerfStage
import io.legado.app.core.host.shelfkerf.ShelfkerfStats
import kotlin.math.abs
import kotlin.math.min

/**
 * 书架锯缝状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，锯缝宽 / 书厚差钳制与
 * 夹书判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① gapWidthMm 钳到 [0, 20]，越界计 clamped。
 * - ② bookThicknessDeltaMm 钳到 [-10, 30]，越界计 clamped。
 * - ③ fit = min(1, 1 − |gapWidthMm − bookThicknessDeltaMm| / 30)，钳到 [0, 1]。
 * - ④ fit < 0.2 时 pinching=true，计 pinching。
 * - ⑤ 同缝宽同厚差重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / pinching）/ Empty（未设锯缝）/ Failed。
 */
class ShelfkerfHost {

    private companion object {
        /** 锯缝宽下限（判据①）。 */
        const val GAP_MIN = 0f

        /** 锯缝宽上限（判据①）。 */
        const val GAP_MAX = 20f

        /** 书厚差下限（判据②）。 */
        const val DELTA_MIN = -10f

        /** 书厚差上限（判据②）。 */
        const val DELTA_MAX = 30f

        /** 贴合度归一上限（判据③）。 */
        const val FIT_MAX = 1f

        /** 离差折算除数（判据③）。 */
        const val SPAN_DIVISOR = 30f

        /** 夹书阈值：贴合度严格低于此值即夹住（判据④）。 */
        const val PINCH_THRESHOLD = 0.2f
    }

    /** 当前锯缝快照（不可变，外部只读）。 */
    var state: KerfState = KerfState(
        spec = KerfSpec(gapWidthMm = GAP_MIN, bookThicknessDeltaMm = DELTA_MIN),
        fit = 0f,
        pinching = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfkerfStage = ShelfkerfStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfkerfMark = ShelfkerfMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfkerfStats = ShelfkerfStats.Empty
        private set

    /** 锯缝宽是否已设置；未设置落 Empty（判据⑥）。 */
    private var hasGap: Boolean = false

    /** 当前锯缝宽（钳制后）。 */
    private var gap: Float = GAP_MIN

    /** 当前书厚差（钳制后）。 */
    private var delta: Float = DELTA_MIN

    /** 上一条原始锯缝宽；用于判据⑤幂等比对。 */
    private var lastRawGap: Float? = null

    /** 上一条原始书厚差；用于判据⑤幂等比对。 */
    private var lastRawDelta: Float? = null

    /** 降级置位：发生过 clamped / pinching 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 上一帧夹书状态：用于 false→true 边沿触发，延续态不重复计数。 */
    private var wasPinching: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfkerfEvent): KerfState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfkerfEvent.SetGap -> onSetGap(event.g)
            is ShelfkerfEvent.SetDelta -> onSetDelta(event.d)
            ShelfkerfEvent.Reset -> onReset()
        }
    }

    private fun onSetGap(g: Float): KerfState {
        if (stage == ShelfkerfStage.Failed) {
            return reject()
        }
        if (!g.isFinite()) {
            return fail("锯缝宽非有限值：$g")
        }

        val clamped = g < GAP_MIN || g > GAP_MAX
        gap = g.coerceIn(GAP_MIN, GAP_MAX)
        hasGap = true
        val idempotent = lastRawGap != null && lastRawDelta != null &&
            lastRawGap == g && lastRawDelta == delta
        lastRawGap = g
        lastRawDelta = delta

        val nextPinching = isPinching()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfkerfMark.CLAMPED
            }
            nextPinching && !wasPinching -> {
                degraded = true
                stats = stats.copy(pinchingCount = stats.pinchingCount + 1)
                lastMark = ShelfkerfMark.PINCHING
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfkerfMark.IDEMPOTENT
            }
            else -> lastMark = ShelfkerfMark.PLAIN
        }
        wasPinching = nextPinching
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetDelta(d: Float): KerfState {
        if (stage == ShelfkerfStage.Failed) {
            return reject()
        }
        // 判据⑥：未设锯缝宽时厚差动作被拒，快照保持空态。
        if (!hasGap) {
            return reject()
        }
        if (!d.isFinite()) {
            return fail("书厚差非有限值：$d")
        }

        val clamped = d < DELTA_MIN || d > DELTA_MAX
        delta = d.coerceIn(DELTA_MIN, DELTA_MAX)
        val idempotent = lastRawGap != null && lastRawDelta != null &&
            lastRawGap == gap && lastRawDelta == d
        lastRawGap = gap
        lastRawDelta = d

        val nextPinching = isPinching()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfkerfMark.CLAMPED
            }
            nextPinching && !wasPinching -> {
                degraded = true
                stats = stats.copy(pinchingCount = stats.pinchingCount + 1)
                lastMark = ShelfkerfMark.PINCHING
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfkerfMark.IDEMPOTENT
            }
            else -> lastMark = ShelfkerfMark.PLAIN
        }
        wasPinching = nextPinching
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): KerfState {
        gap = GAP_MIN
        delta = DELTA_MIN
        hasGap = false
        lastRawGap = null
        lastRawDelta = null
        wasPinching = false
        degraded = false
        stage = ShelfkerfStage.Empty
        reason = null
        lastMark = ShelfkerfMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfkerfStage.Failed) {
            return
        }
        stage = when {
            !hasGap -> ShelfkerfStage.Empty
            degraded -> ShelfkerfStage.Degraded
            else -> ShelfkerfStage.Ready
        }
    }

    private fun reject(): KerfState {
        lastMark = ShelfkerfMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(message: String): KerfState {
        stage = ShelfkerfStage.Failed
        reason = message
        lastMark = ShelfkerfMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): KerfState {
        val fit = if (hasGap) computeFit() else 0f
        state = KerfState(
            spec = KerfSpec(gapWidthMm = gap, bookThicknessDeltaMm = delta),
            fit = fit,
            pinching = hasGap && isPinching(),
        )
        return state
    }

    /** 贴合度 = min(1, 1 − |缝宽 − 厚差| / 30)，钳到 [0, 1]（判据③）。 */
    private fun computeFit(): Float {
        val raw = FIT_MAX - abs(gap - delta) / SPAN_DIVISOR
        return min(FIT_MAX, raw.coerceIn(0f, FIT_MAX))
    }

    /** 贴合度严格低于 0.2 即夹书（判据④）。 */
    private fun isPinching(): Boolean = computeFit() < PINCH_THRESHOLD - 1e-6f
}
