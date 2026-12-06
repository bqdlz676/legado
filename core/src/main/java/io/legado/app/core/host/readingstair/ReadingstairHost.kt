package io.legado.app.core.host.readingstair

import io.legado.app.core.host.readingstair.ReadingstairEvent
import io.legado.app.core.host.readingstair.ReadingstairMark
import io.legado.app.core.host.readingstair.ReadingstairStage
import io.legado.app.core.host.readingstair.ReadingstairStats
import io.legado.app.core.host.readingstair.StairSpec
import io.legado.app.core.host.readingstair.StairState
import kotlin.math.abs
import kotlin.math.min

/**
 * 阅读阶梯状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，踏步高 / 踏面深钳制、
 * 舒适度折算与陡危判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① riserMm 钳到 [120, 220]，越界计 clamped。
 * - ② treadMm 钳到 [200, 400]，越界计 clamped。
 * - ③ comfort = min(1, (1 − |踏步高−170|/220)×0.5 + 踏面深/400×0.5)，钳到 [0, 1]。
 * - ④ riserMm > 200 时 steep=true，计 steep。
 * - ⑤ 同踏步高同踏面深幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / steep）/ Empty（未设踏步）/ Failed。
 */
class ReadingstairHost {

    private companion object {
        /** 踏步高下限（毫米，判据①）。 */
        const val RISER_MIN = 120f

        /** 踏步高上限（毫米，判据①）。 */
        const val RISER_MAX = 220f

        /** 踏面深下限（毫米，判据②）。 */
        const val TREAD_MIN = 200f

        /** 踏面深上限（毫米，判据②）。 */
        const val TREAD_MAX = 400f

        /** 踏步高理想基准：170mm 时高度项为 1（判据③）。 */
        const val RISER_IDEAL = 170f

        /** 踏步高偏差满档基准：220mm 偏差（判据③）。 */
        const val RISER_SPAN = 220f

        /** 踏面深满档基准：400mm 时深度比为 1（判据③）。 */
        const val TREAD_BASE = 400f

        /** 高度项权重（判据③）。 */
        const val RISER_WEIGHT = 0.5f

        /** 深度项权重（判据③）。 */
        const val TREAD_WEIGHT = 0.5f

        /** 舒适度下限（判据③）。 */
        const val COMF_MIN = 0f

        /** 舒适度上限（判据③）。 */
        const val COMF_MAX = 1f

        /** 陡危闸门：踏步高严格大于 200mm（判据④）。 */
        const val STEEP_GATE = 200f
    }

    /** 当前阶梯快照（不可变，外部只读）。 */
    var state: StairState = StairState(
        spec = StairSpec(riserMm = RISER_IDEAL, treadMm = TREAD_MIN),
        comfort = COMF_MIN,
        steep = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingstairStage = ReadingstairStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingstairMark = ReadingstairMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingstairStats = ReadingstairStats.Empty
        private set

    /** 当前踏步高（已钳制）。 */
    private var riser: Float = RISER_IDEAL

    /** 当前踏面深（已钳制）。 */
    private var tread: Float = TREAD_MIN

    /** 是否已设踏步高（判据⑥ Empty 口径）。 */
    private var riserKnown: Boolean = false

    /** 是否已设踏面深；踏面深未上报前默认 200mm 不参与陡危判定，避免空数据误报。 */
    private var treadKnown: Boolean = false

    /** 当前陡危标记（快照回读）。 */
    private var steep: Boolean = false

    /** 当前舒适度（快照回读）。 */
    private var comfort: Float = COMF_MIN

    /** 上一条原始踏步高；用于判据⑤幂等比对。 */
    private var rawRiser: Float? = null

    /** 上一条原始踏面深；用于判据⑤幂等比对。 */
    private var rawTread: Float? = null

    /** 降级置位：发生过 clamped / steep 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingstairEvent): StairState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingstairEvent.SetRiser -> onSetRiser(event.r)
            is ReadingstairEvent.SetTread -> onSetTread(event.t)
            ReadingstairEvent.Reset -> onReset()
        }
    }

    private fun onSetRiser(r: Float): StairState {
        if (stage == ReadingstairStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("踏步高非有限值：$r")
            return state
        }
        riserKnown = true

        // 判据⑤：连续同踏步高同踏面深幂等，早退不改状态，避免重复累加陡危 / 钳制计数。
        val idempotent = rawRiser != null && rawRiser == r && rawTread != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingstairMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < RISER_MIN || r > RISER_MAX
        riser = r.coerceIn(RISER_MIN, RISER_MAX)
        rawRiser = r

        recomputeComfort()
        refreshSteep()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingstairMark.CLAMPED
            }
            steep -> lastMark = ReadingstairMark.STEEP
            else -> lastMark = ReadingstairMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTread(t: Float): StairState {
        if (stage == ReadingstairStage.Failed) {
            return reject()
        }
        // 判据⑥：未设踏步高时踏面深上报被拒，快照保持 Empty。
        if (!riserKnown) {
            return reject()
        }
        if (t.isNaN() || t.isInfinite()) {
            fail("踏面深非有限值：$t")
            return state
        }
        treadKnown = true

        // 判据⑤：连续同踏面深同踏步高幂等，早退不改状态。
        val idempotent = rawRiser != null && rawTread != null && rawTread == t
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingstairMark.IDEMPOTENT
            return publish()
        }

        val clamped = t < TREAD_MIN || t > TREAD_MAX
        tread = t.coerceIn(TREAD_MIN, TREAD_MAX)
        rawTread = t

        recomputeComfort()
        refreshSteep()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingstairMark.CLAMPED
        } else {
            lastMark = ReadingstairMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：舒适度 = min(1, (1 − |高−170|/220)×0.5 + 深/400×0.5)，再钳到 [0, 1]。 */
    private fun recomputeComfort() {
        val risePart = (1f - abs(riser - RISER_IDEAL) / RISER_SPAN) * RISER_WEIGHT
        val treadPart = tread / TREAD_BASE * TREAD_WEIGHT
        val rawComf = risePart + treadPart
        comfort = min(COMF_MAX, rawComf.coerceIn(COMF_MIN, COMF_MAX))
    }

    /** 判据④：踏步高 > 200mm 判陡危；踏面深未上报前不判，仅在 false→true 跃迁时落账。 */
    private fun refreshSteep() {
        val nextSteep = treadKnown && riser > STEEP_GATE
        if (nextSteep && !steep) {
            degraded = true
            stats = stats.copy(steepCount = stats.steepCount + 1)
        }
        steep = nextSteep
    }

    private fun onReset(): StairState {
        riser = RISER_IDEAL
        tread = TREAD_MIN
        riserKnown = false
        treadKnown = false
        steep = false
        comfort = COMF_MIN
        rawRiser = null
        rawTread = null
        degraded = false
        stage = ReadingstairStage.Empty
        reason = null
        lastMark = ReadingstairMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingstairStage.Failed) {
            return
        }
        stage = when {
            !riserKnown -> ReadingstairStage.Empty
            degraded -> ReadingstairStage.Degraded
            else -> ReadingstairStage.Ready
        }
    }

    private fun reject(): StairState {
        lastMark = ReadingstairMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingstairStage.Failed
        lastMark = ReadingstairMark.INVALID
    }

    private fun publish(): StairState {
        state = StairState(
            spec = StairSpec(riserMm = riser, treadMm = tread),
            comfort = comfort,
            steep = steep,
        )
        return state
    }
}
