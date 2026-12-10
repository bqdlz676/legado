package io.legado.app.core.host.readingtriclinium

import io.legado.app.core.host.readingtriclinium.ReadingtricliniumEvent
import io.legado.app.core.host.readingtriclinium.ReadingtricliniumMark
import io.legado.app.core.host.readingtriclinium.ReadingtricliniumStage
import io.legado.app.core.host.readingtriclinium.ReadingtricliniumStats
import io.legado.app.core.host.readingtriclinium.TricliniumSpec
import io.legado.app.core.host.readingtriclinium.TricliniumState
import kotlin.math.min

/**
 * 三榻厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，榻数 / 灯距钳制与
 * 昏暗判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① couches 钳到 [1, 9]，越界计 clamped。
 * - ② lampMm 钳到 [200, 1600]，越界计 clamped。
 * - ③ conviviality = min(1, 榻数/9×0.45 + 灯距/1600×0.55)，再钳到 [0,1]。
 * - ④ lampMm < 400 时 dim=true，计 dim（400 不判）。
 * - ⑤ 同榻数 / 灯距重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped/dim）/ Empty（未设榻数）/ Failed。
 */
class ReadingtricliniumHost {

    private companion object {
        /** 榻数下限（判据①）。 */
        const val COUCH_MIN = 1

        /** 榻数上限（判据①）。 */
        const val COUCH_MAX = 9

        /** 灯距下限（判据②）。 */
        const val LAMP_MIN = 200

        /** 灯距上限（判据②）。 */
        const val LAMP_MAX = 1600

        /** 昏暗阈值：灯距严格小于此值判 dim（判据④）。 */
        const val DIM_BELOW = 400

        /** 榻数折合闲谈氛围权重（判据③）。 */
        const val WEIGHT_COUCH = 0.45f

        /** 灯距折合闲谈氛围权重（判据③）。 */
        const val WEIGHT_LAMP = 0.55f

        /** 榻数折算满额（判据③）。 */
        const val COUCH_DENOM = 9f

        /** 灯距折算满额（判据③）。 */
        const val LAMP_DENOM = 1600f
    }

    /** 当前三榻厅快照（不可变，外部只读）；未设榻数时规格为零值。 */
    var state: TricliniumState = TricliniumState(
        spec = TricliniumSpec(couches = 0, lampMm = 0),
        conviviality = 0f,
        dim = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingtricliniumStage = ReadingtricliniumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingtricliniumMark = ReadingtricliniumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingtricliniumStats = ReadingtricliniumStats.Empty
        private set

    /** 当前榻数；null 表示未设榻数（Empty）。 */
    private var couches: Int? = null

    /** 当前灯距（判据②）。 */
    private var lamp: Int = 0

    /** 是否已设过榻数；未设落 Empty（判据⑥）。 */
    private var couchesSet: Boolean = false

    /** 灯距是否已设过；用于区分首次下发与同值幂等。 */
    private var lampSet: Boolean = false

    /** 降级置位：发生过 clamped / dim 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingtricliniumEvent): TricliniumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingtricliniumEvent.SetCouches -> onSetCouches(event.n)
            is ReadingtricliniumEvent.SetLamp -> onSetLamp(event.mm)
            is ReadingtricliniumEvent.Reset -> onReset()
        }
    }

    private fun onSetCouches(raw: Int): TricliniumState {
        if (stage == ReadingtricliniumStage.Failed) {
            return reject()
        }
        val stored = couches
        if (couchesSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingtricliniumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < COUCH_MIN || raw > COUCH_MAX
        couches = raw.coerceIn(COUCH_MIN, COUCH_MAX)
        couchesSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) ReadingtricliniumMark.CLAMPED else ReadingtricliniumMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLamp(raw: Int): TricliniumState {
        if (stage == ReadingtricliniumStage.Failed) {
            return reject()
        }
        if (!couchesSet) {
            return reject()
        }
        if (lampSet && raw == lamp) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingtricliniumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < LAMP_MIN || raw > LAMP_MAX
        lamp = raw.coerceIn(LAMP_MIN, LAMP_MAX)
        lampSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (dimOf()) {
            degraded = true
            stats = stats.copy(dimCount = stats.dimCount + 1)
        }
        lastMark = when {
            dimOf() -> ReadingtricliniumMark.DIM
            clamped -> ReadingtricliniumMark.CLAMPED
            else -> ReadingtricliniumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): TricliniumState {
        couches = null
        lamp = 0
        couchesSet = false
        lampSet = false
        degraded = false
        reason = null
        stage = ReadingtricliniumStage.Empty
        lastMark = ReadingtricliniumMark.PLAIN
        return publish()
    }

    /** 闲谈氛围：榻数/9×0.45 + 灯距/1600×0.55，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun convivialityOf(): Float {
        if (!couchesSet) {
            return 0f
        }
        val couchPart = (couches ?: 0).toFloat() / COUCH_DENOM * WEIGHT_COUCH
        val lampPart = lamp.toFloat() / LAMP_DENOM * WEIGHT_LAMP
        val raw = min(1f, couchPart + lampPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 昏暗：灯距已设且严格小于 400（判据④）。 */
    private fun dimOf(): Boolean = lampSet && lamp < DIM_BELOW

    private fun refreshStage() {
        if (stage == ReadingtricliniumStage.Failed) {
            return
        }
        stage = when {
            !couchesSet -> ReadingtricliniumStage.Empty
            degraded -> ReadingtricliniumStage.Degraded
            else -> ReadingtricliniumStage.Ready
        }
    }

    private fun reject(): TricliniumState {
        lastMark = ReadingtricliniumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingtricliniumStage.Failed
        lastMark = ReadingtricliniumMark.INVALID
    }

    private fun publish(): TricliniumState {
        val spec = TricliniumSpec(couches = couches ?: 0, lampMm = lamp)
        state = TricliniumState(spec = spec, conviviality = convivialityOf(), dim = dimOf())
        return state
    }
}
