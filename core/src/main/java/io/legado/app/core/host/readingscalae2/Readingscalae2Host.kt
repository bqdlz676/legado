package io.legado.app.core.host.readingscalae2

import io.legado.app.core.host.readingscalae2.Readingscalae2Event
import io.legado.app.core.host.readingscalae2.Readingscalae2Mark
import io.legado.app.core.host.readingscalae2.Readingscalae2Stage
import io.legado.app.core.host.readingscalae2.Readingscalae2Stats
import io.legado.app.core.host.readingscalae2.Scalae2Spec
import io.legado.app.core.host.readingscalae2.Scalae2State

/**
 * 梯级状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，级数 / 踏面深钳制与
 * 陡窄判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① risers 钳到 [2, 18]，越界计 clamped。
 * - ② treadMm 钳到 [200, 500]，越界计 clamped。
 * - ③ climb = min(1, 级数/18×0.45 + (500−踏面深)/300×0.55)，再钳到 [0,1]。
 * - ④ treadMm < 280 时 steep=true，计 steep（280 不判）。
 * - ⑤ 同级数同踏面重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / steep）/ Empty（未设级数）/ Failed。
 */
class Readingscalae2Host {

    private companion object {
        /** 级数下限（判据①）。 */
        const val RISER_MIN = 2

        /** 级数上限（判据①）。 */
        const val RISER_MAX = 18

        /** 级数归一基准：18 级时级数项为 1（判据③）。 */
        const val RISER_BASE = 18f

        /** 级数项权重（判据③）。 */
        const val RISER_WEIGHT = 0.45f

        /** 踏面深下限（判据②）。 */
        const val TREAD_MIN = 200

        /** 踏面深上限（判据②）。 */
        const val TREAD_MAX = 500

        /** 踏面归一基准：300mm 落差对应踏面项为 1（判据③）。 */
        const val TREAD_BASE = 300f

        /** 踏面项权重（判据③）。 */
        const val TREAD_WEIGHT = 0.55f

        /** 陡窄闸门：踏面深严格小于此值判 steep（判据④）。 */
        const val STEEP_BELOW = 280

        /** 攀爬感下限（判据③）。 */
        const val CLIMB_MIN = 0f

        /** 攀爬感上限（判据③）。 */
        const val CLIMB_MAX = 1f
    }

    /** 当前梯级快照（不可变，外部只读）；未设级数时规格为零值。 */
    var state: Scalae2State = Scalae2State(
        spec = Scalae2Spec(risers = RISER_MIN, treadMm = TREAD_MIN),
        climb = 0f,
        steep = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingscalae2Stage = Readingscalae2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingscalae2Mark = Readingscalae2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingscalae2Stats = Readingscalae2Stats.Empty
        private set

    /** 当前级数（已钳制）。 */
    private var risers: Int = RISER_MIN

    /** 当前踏面深（已钳制）。 */
    private var tread: Int = TREAD_MIN

    /** 是否已设级数（判据⑥ Empty 口径）。 */
    private var risersKnown: Boolean = false

    /** 是否已设踏面；未设前不触发陡窄回读，避免空数据误报。 */
    private var treadKnown: Boolean = false

    /** 当前陡窄标记（快照回读）。 */
    private var steep: Boolean = false

    /** 当前攀爬感（快照回读）。 */
    private var climb: Float = 0f

    /** 上一条原始级数；用于判据⑤幂等比对。 */
    private var rawRisers: Int? = null

    /** 上一条原始踏面深；用于判据⑤幂等比对。 */
    private var rawTread: Int? = null

    /** 降级置位：发生过 clamped / steep 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingscalae2Event): Scalae2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingscalae2Event.SetRisers -> onSetRisers(event.n)
            is Readingscalae2Event.SetTread -> onSetTread(event.mm)
            Readingscalae2Event.Reset -> onReset()
        }
    }

    private fun onSetRisers(n: Int): Scalae2State {
        if (stage == Readingscalae2Stage.Failed) {
            return reject()
        }

        // 判据⑤：两值均已设且级数未变才幂等，早退不改状态，避免重复累加钳制 / 陡窄计数。
        val idempotent = rawRisers != null && rawRisers == n && treadKnown
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingscalae2Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < RISER_MIN || n > RISER_MAX
        risers = n.coerceIn(RISER_MIN, RISER_MAX)
        rawRisers = n
        risersKnown = true

        // 判据④：踏面未上报时不据默认零值判陡窄；齐套后按 false→true 跃迁落账一次。
        val wasSteep = steep
        recomputeClimb()
        val steepNow = treadKnown && tread < STEEP_BELOW
        steep = steepNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Readingscalae2Mark.CLAMPED
            }
            steepNow -> {
                degraded = true
                if (!wasSteep) {
                    stats = stats.copy(steepCount = stats.steepCount + 1)
                }
                lastMark = Readingscalae2Mark.STEEP
            }
            else -> lastMark = Readingscalae2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTread(n: Int): Scalae2State {
        if (stage == Readingscalae2Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设级数时踏面上报被拒，快照保持 Empty（踏面先于级数判 rejected）。

        if (!risersKnown) {
            return reject()
        }

        val idempotent = rawRisers != null && rawTread != null && rawTread == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingscalae2Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < TREAD_MIN || n > TREAD_MAX
        tread = n.coerceIn(TREAD_MIN, TREAD_MAX)
        rawTread = n
        treadKnown = true

        // 判据④：只在 false→true 跃迁时落一次陡窄账，重复落定事件不重复累计。
        val wasSteep = steep
        recomputeClimb()
        val steepNow = tread < STEEP_BELOW
        steep = steepNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Readingscalae2Mark.CLAMPED
            }
            steepNow -> {
                degraded = true
                if (!wasSteep) {
                    stats = stats.copy(steepCount = stats.steepCount + 1)
                }
                lastMark = Readingscalae2Mark.STEEP
            }
            else -> lastMark = Readingscalae2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：攀爬感 = min(1, 级数/18×0.45 + (500−踏面深)/300×0.55)，再钳到 [0, 1]。 */
    private fun recomputeClimb() {
        val riserPart = risers.toFloat() / RISER_BASE * RISER_WEIGHT
        val treadPart = (TREAD_MAX - tread).toFloat() / TREAD_BASE * TREAD_WEIGHT
        val rawClimb = riserPart + treadPart
        climb = minOf(CLIMB_MAX, rawClimb.coerceIn(CLIMB_MIN, CLIMB_MAX))
    }

    private fun onReset(): Scalae2State {
        risers = RISER_MIN
        tread = TREAD_MIN
        risersKnown = false
        treadKnown = false
        steep = false
        climb = 0f
        rawRisers = null
        rawTread = null
        degraded = false
        stage = Readingscalae2Stage.Empty
        reason = null
        lastMark = Readingscalae2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Readingscalae2Stage.Failed) {
            return
        }
        stage = when {
            !risersKnown -> Readingscalae2Stage.Empty
            degraded -> Readingscalae2Stage.Degraded
            else -> Readingscalae2Stage.Ready
        }
    }

    private fun reject(): Scalae2State {
        lastMark = Readingscalae2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 本包入参均为 Int，无非有限浮点入口；该分支为契约对齐保留，运行期不可达。
        reason = reasonText
        stage = Readingscalae2Stage.Failed
        lastMark = Readingscalae2Mark.INVALID
    }

    private fun publish(): Scalae2State {
        state = Scalae2State(
            spec = Scalae2Spec(risers = risers, treadMm = tread),
            climb = climb,
            steep = steep,
        )
        return state
    }
}
