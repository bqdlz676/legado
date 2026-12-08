package io.legado.app.core.host.shelfogee

import io.legado.app.core.host.shelfogee.OgeeSpec
import io.legado.app.core.host.shelfogee.OgeeState
import io.legado.app.core.host.shelfogee.ShelfogeeEvent
import io.legado.app.core.host.shelfogee.ShelfogeeMark
import io.legado.app.core.host.shelfogee.ShelfogeeStage
import io.legado.app.core.host.shelfogee.ShelfogeeStats
import kotlin.math.abs
import kotlin.math.min

/**
 * 葱形拱状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，拱高 / 矢跨比钳制、
 * 优雅度折算与失稳判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① archRiseMm 钳到 [40, 240]，越界计 clamped。
 * - ② riseSpanRatio 钳到 [0.1, 1.0]，越界计 clamped。
 * - ③ elegance = min(1, (1 − |矢跨比−0.5|/1.0)×0.6 + 拱高/240×0.4)，钳到 [0, 1]。
 * - ④ riseSpanRatio < 0.2 时 unstable=true，计 unstable。
 * - ⑤ 同拱高同比幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / unstable）/ Empty（未设拱高）/ Failed。
 */
class ShelfogeeHost {

    private companion object {
        /** 拱高下限（毫米，判据①）。 */
        const val RISE_MIN = 40f

        /** 拱高上限（毫米，判据①）。 */
        const val RISE_MAX = 240f

        /** 矢跨比下限（判据②）。 */
        const val RATIO_MIN = 0.1f

        /** 矢跨比上限（判据②）。 */
        const val RATIO_MAX = 1.0f

        /** 拱高折算基准：240mm 时拱高项为 1（判据③）。 */
        const val RISE_BASE = 240f

        /** 拱高项权重（判据③）。 */
        const val RISE_WEIGHT = 0.4f

        /** 矢跨比项权重（判据③）。 */
        const val RATIO_WEIGHT = 0.6f

        /** 矢跨比居中基准：0.5 时矢跨比项最饱满（判据③）。 */
        const val RATIO_CENTER = 0.5f

        /** 矢跨比偏离基准的归一化跨度（判据③）。 */
        const val RATIO_SPREAD = 1.0f

        /** 优雅度下限（判据③）。 */
        const val ELEGANCE_MIN = 0f

        /** 优雅度上限（判据③）。 */
        const val ELEGANCE_MAX = 1f

        /** 失稳闸门：矢跨比严格小于 0.2 才判失稳（判据④）。 */
        const val UNSTABLE_GATE = 0.2f
    }

    /** 当前葱形拱快照（不可变，外部只读）。 */
    var state: OgeeState = OgeeState(
        spec = OgeeSpec(archRiseMm = RISE_MIN, riseSpanRatio = RATIO_MIN),
        elegance = 0f,
        unstable = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfogeeStage = ShelfogeeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfogeeMark = ShelfogeeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfogeeStats = ShelfogeeStats.Empty
        private set

    /** 当前拱高（已钳制）。 */
    private var riseMm: Float = RISE_MIN

    /** 当前矢跨比（已钳制）。 */
    private var ratio: Float = RATIO_MIN

    /** 是否已设拱高（判据⑥ Empty 口径）。 */
    private var riseKnown: Boolean = false

    /** 是否已设矢跨比；未设前不触发失稳标记，避免空数据误报。 */
    private var ratioKnown: Boolean = false

    /** 当前失稳标记（快照回读）。 */
    private var unstable: Boolean = false

    /** 当前优雅度（快照回读）。 */
    private var elegance: Float = 0f

    /** 上一条原始拱高；用于判据⑤幂等比对。 */
    private var rawRise: Float? = null

    /** 上一条原始矢跨比；用于判据⑤幂等比对。 */
    private var rawRatio: Float? = null

    /** 降级置位：发生过 clamped / unstable 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfogeeEvent): OgeeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfogeeEvent.SetRise -> onSetRise(event.r)
            is ShelfogeeEvent.SetRatio -> onSetRatio(event.k)
            ShelfogeeEvent.Reset -> onReset()
        }
    }

    private fun onSetRise(r: Float): OgeeState {
        if (stage == ShelfogeeStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("拱高非有限值：$r")
            return state
        }
        riseKnown = true

        // 判据⑤：连续同拱高同比幂等，早退不改状态，避免重复累加失稳 / 钳制计数。
        val idempotent = rawRise != null && rawRise == r && rawRatio != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfogeeMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < RISE_MIN || r > RISE_MAX
        riseMm = r.coerceIn(RISE_MIN, RISE_MAX)
        rawRise = r

        recomputeElegance()
        // 失稳由矢跨比闸门共同判定：拱高事件只回读快照标记，不重复累计失稳计数，避免同态双计。
        unstable = ratioKnown && ratio < UNSTABLE_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfogeeMark.CLAMPED
        } else {
            lastMark = ShelfogeeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetRatio(k: Float): OgeeState {
        if (stage == ShelfogeeStage.Failed) {
            return reject()
        }
        // 判据⑥：未设拱高时矢跨比上报被拒，快照保持 Empty。
        if (!riseKnown) {
            return reject()
        }
        if (k.isNaN() || k.isInfinite()) {
            fail("矢跨比非有限值：$k")
            return state
        }
        ratioKnown = true

        // 判据⑤：连续同比同拱高幂等，早退不改状态。
        val idempotent = rawRise != null && rawRatio != null && rawRatio == k
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfogeeMark.IDEMPOTENT
            return publish()
        }

        val clamped = k < RATIO_MIN || k > RATIO_MAX
        ratio = k.coerceIn(RATIO_MIN, RATIO_MAX)
        rawRatio = k

        recomputeElegance()
        unstable = ratio < UNSTABLE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfogeeMark.CLAMPED
            }
            unstable -> {
                degraded = true
                stats = stats.copy(unstableCount = stats.unstableCount + 1)
                lastMark = ShelfogeeMark.UNSTABLE
            }
            else -> lastMark = ShelfogeeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：优雅度 = min(1, (1 − |矢跨比−0.5|/1.0)×0.6 + 拱高/240×0.4)，再钳到 [0, 1]。 */
    private fun recomputeElegance() {
        val ratioPart = (1f - abs(ratio - RATIO_CENTER) / RATIO_SPREAD) * RATIO_WEIGHT
        val risePart = riseMm / RISE_BASE * RISE_WEIGHT
        val rawElegance = ratioPart + risePart
        elegance = min(ELEGANCE_MAX, rawElegance.coerceIn(ELEGANCE_MIN, ELEGANCE_MAX))
    }

    private fun onReset(): OgeeState {
        riseMm = RISE_MIN
        ratio = RATIO_MIN
        riseKnown = false
        ratioKnown = false
        unstable = false
        elegance = 0f
        rawRise = null
        rawRatio = null
        degraded = false
        stage = ShelfogeeStage.Empty
        reason = null
        lastMark = ShelfogeeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfogeeStage.Failed) {
            return
        }
        stage = when {
            !riseKnown -> ShelfogeeStage.Empty
            degraded -> ShelfogeeStage.Degraded
            else -> ShelfogeeStage.Ready
        }
    }

    private fun reject(): OgeeState {
        lastMark = ShelfogeeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfogeeStage.Failed
        lastMark = ShelfogeeMark.INVALID
    }

    private fun publish(): OgeeState {
        state = OgeeState(
            spec = OgeeSpec(archRiseMm = riseMm, riseSpanRatio = ratio),
            elegance = elegance,
            unstable = unstable,
        )
        return state
    }
}
