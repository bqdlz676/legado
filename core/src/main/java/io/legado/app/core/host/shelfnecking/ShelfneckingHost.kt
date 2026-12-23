package io.legado.app.core.host.shelfnecking

import io.legado.app.core.host.shelfnecking.NeckingSpec
import io.legado.app.core.host.shelfnecking.NeckingState
import io.legado.app.core.host.shelfnecking.ShelfneckingEvent
import io.legado.app.core.host.shelfnecking.ShelfneckingMark
import io.legado.app.core.host.shelfnecking.ShelfneckingStage
import io.legado.app.core.host.shelfnecking.ShelfneckingStats
import kotlin.math.min

/**
 * 书架柱颈箍状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，颈高 / 箍数钳制、
 * 收分过渡折算与脱箍判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① neckHeightMm 钳到 [8, 120]，越界计 clamped。
 * - ② bandCount 钳到 [1, 6]，越界计 clamped。
 * - ③ taper = min(1, 颈高/120×0.6 + 箍数/6×0.4)，钳到 [0, 1]。
 * - ④ neckHeightMm < 20f 时 slipped=true，计 slipped。
 * - ⑤ 同高同箍幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / slipped）/ Empty（未设颈高）/ Failed。
 */
class ShelfneckingHost {

    private companion object {
        /** 颈高下限（毫米，判据①）。 */
        const val HEIGHT_MIN = 8f

        /** 颈高上限（毫米，判据①）。 */
        const val HEIGHT_MAX = 120f

        /** 颈高折算基准：120mm 时颈高项为 1（判据③）。 */
        const val HEIGHT_BASE = 120f

        /** 颈高项权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.6f

        /** 箍数下限（判据②）。 */
        const val BAND_MIN = 1

        /** 箍数上限（判据②）。 */
        const val BAND_MAX = 6

        /** 箍数折算基准：6 箍时箍数项为 1（判据③）。 */
        const val BAND_BASE = 6f

        /** 箍数项权重（判据③）。 */
        const val BAND_WEIGHT = 0.4f

        /** 收分过渡下限（判据③）。 */
        const val TAPER_MIN = 0f

        /** 收分过渡上限（判据③）。 */
        const val TAPER_MAX = 1f

        /** 脱箍闸门：颈高严格小于 20mm 才计入脱箍（判据④）。 */
        const val SLIP_GATE = 20f
    }

    /** 当前柱颈箍快照（不可变，外部只读）。 */
    var state: NeckingState = NeckingState(
        spec = NeckingSpec(neckHeightMm = HEIGHT_MIN, bandCount = BAND_MIN),
        taper = 0f,
        slipped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfneckingStage = ShelfneckingStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfneckingMark = ShelfneckingMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfneckingStats = ShelfneckingStats.Empty
        private set

    /** 当前颈高（已钳制）。 */
    private var heightMm: Float = HEIGHT_MIN

    /** 当前箍数（已钳制）。 */
    private var bands: Int = BAND_MIN

    /** 是否已设颈高（判据⑥ Empty 口径）。 */
    private var heightKnown: Boolean = false

    /** 当前脱箍标记（快照回读）。 */
    private var slipped: Boolean = false

    /** 当前收分过渡（快照回读）。 */
    private var taper: Float = 0f

    /** 上一条原始颈高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 上一条原始箍数；用于判据⑤幂等比对。 */
    private var rawBands: Int? = null

    /** 降级置位：发生过 clamped / slipped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfneckingEvent): NeckingState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfneckingEvent.SetHeight -> onSetHeight(event.v)
            is ShelfneckingEvent.SetBands -> onSetBands(event.n)
            ShelfneckingEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(v: Float): NeckingState {
        if (stage == ShelfneckingStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("颈高非有限值：$v")
            return state
        }
        heightKnown = true

        // 判据⑤：连续同高同箍幂等，早退不改状态，避免重复累加脱箍 / 钳制计数。
        val idempotent = rawHeight != null && rawHeight == v && rawBands != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfneckingMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < HEIGHT_MIN || v > HEIGHT_MAX
        heightMm = v.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = v

        recomputeTaper()
        // 脱箍由颈高闸门判定；按 false→true 跃迁落账一次，同态重复落定不双计。
        val wasSlip = slipped
        val slipNow = heightMm < SLIP_GATE
        slipped = slipNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfneckingMark.CLAMPED
            }
            slipNow -> {
                degraded = true
                if (!wasSlip) {
                    stats = stats.copy(slippedCount = stats.slippedCount + 1)
                }
                lastMark = ShelfneckingMark.SLIPPED
            }
            else -> lastMark = ShelfneckingMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBands(n: Int): NeckingState {
        if (stage == ShelfneckingStage.Failed) {
            return reject()
        }
        // 判据⑥：未设颈高时箍数上报被拒，快照保持 Empty。
        if (!heightKnown) {
            return reject()
        }

        // 判据⑤：连续同箍同高幂等，早退不改状态。
        val idempotent = rawHeight != null && rawBands != null && rawBands == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfneckingMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < BAND_MIN || n > BAND_MAX
        bands = n.coerceIn(BAND_MIN, BAND_MAX)
        rawBands = n

        recomputeTaper()
        val wasSlip = slipped
        val slipNow = heightMm < SLIP_GATE
        slipped = slipNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfneckingMark.CLAMPED
            }
            slipNow -> {
                degraded = true
                if (!wasSlip) {
                    stats = stats.copy(slippedCount = stats.slippedCount + 1)
                }
                lastMark = ShelfneckingMark.SLIPPED
            }
            else -> lastMark = ShelfneckingMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：收分过渡 = min(1, 颈高/120×0.6 + 箍数/6×0.4)，再钳到 [0, 1]。 */
    private fun recomputeTaper() {
        val heightPart = heightMm / HEIGHT_BASE * HEIGHT_WEIGHT
        val bandPart = bands.toFloat() / BAND_BASE * BAND_WEIGHT
        val rawTaper = heightPart + bandPart
        taper = min(TAPER_MAX, rawTaper.coerceIn(TAPER_MIN, TAPER_MAX))
    }

    private fun onReset(): NeckingState {
        heightMm = HEIGHT_MIN
        bands = BAND_MIN
        heightKnown = false
        slipped = false
        taper = 0f
        rawHeight = null
        rawBands = null
        degraded = false
        stage = ShelfneckingStage.Empty
        reason = null
        lastMark = ShelfneckingMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfneckingStage.Failed) {
            return
        }
        stage = when {
            !heightKnown -> ShelfneckingStage.Empty
            degraded -> ShelfneckingStage.Degraded
            else -> ShelfneckingStage.Ready
        }
    }

    private fun reject(): NeckingState {
        lastMark = ShelfneckingMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfneckingStage.Failed
        lastMark = ShelfneckingMark.INVALID
    }

    private fun publish(): NeckingState {
        state = NeckingState(
            spec = NeckingSpec(neckHeightMm = heightMm, bandCount = bands),
            taper = taper,
            slipped = slipped,
        )
        return state
    }
}
