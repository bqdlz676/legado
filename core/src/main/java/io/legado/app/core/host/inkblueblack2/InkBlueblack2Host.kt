package io.legado.app.core.host.inkblueblack2

import kotlin.math.min

import io.legado.app.core.host.inkblueblack2.Inkblueblack2Event
import io.legado.app.core.host.inkblueblack2.Inkblueblack2Mark
import io.legado.app.core.host.inkblueblack2.Inkblueblack2Stage
import io.legado.app.core.host.inkblueblack2.InkBlueblack2Stats
import io.legado.app.core.host.inkblueblack2.Blueblack2Spec
import io.legado.app.core.host.inkblueblack2.Blueblack2State

/**
 * 蓝黑配色状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，碳黑 / 靛蓝比钳制与
 * 发浊判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① carbon 钳到 [0, 22]，越界计 clamped。
 * - ② indigoRatio 钳到 [0, 1]，越界计 clamped；NaN / Inf 落 Failed 计 invalid。
 * - ③ midnight = 碳黑/22×0.6 + 靛蓝比×0.4，取 min(1) 后钳到 [0,1]。
 * - ④ indigoRatio > 0.9f 时 muddy=true，计 muddy；0.9 不判。
 * - ⑤ 同碳黑 / 靛蓝比重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 靛蓝比在碳黑未设时被拒，计 rejected；四态 Ready / Degraded / Empty / Failed。
 */
class InkBlueblack2Host {

    private companion object {
        /** 碳黑成色下限（判据①）。 */
        const val CARBON_MIN = 0

        /** 碳黑成色上限（判据①）。 */
        const val CARBON_MAX = 22

        /** 靛蓝比下限（判据②）。 */
        const val INDIGO_MIN = 0f

        /** 靛蓝比上限（判据②）。 */
        const val INDIGO_MAX = 1f

        /** 发浊阈值：靛蓝比严格大于此值判 muddy（判据④）。 */
        const val MUDDY_ABOVE = 0.9f

        /** 碳黑折合午夜调权重（判据③）。 */
        const val WEIGHT_CARBON = 0.6f

        /** 靛蓝比折合午夜调权重（判据③）。 */
        const val WEIGHT_INDIGO = 0.4f
    }

    /** 当前配色快照（不可变，外部只读）；未设碳黑时规格为零值。 */
    var state: Blueblack2State = Blueblack2State(
        spec = Blueblack2Spec(carbon = 0, indigoRatio = 0f),
        midnight = 0f,
        muddy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkblueblack2Stage = Inkblueblack2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkblueblack2Mark = Inkblueblack2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkBlueblack2Stats = InkBlueblack2Stats.Empty
        private set

    /** 当前碳黑成色；null 表示未设碳黑（Empty）。 */
    private var carbon: Int? = null

    /** 当前靛蓝掺入比例（判据②）。 */
    private var indigo: Float = 0f

    /** 是否已设过碳黑；未设落 Empty（判据⑥）。 */
    private var carbonSet: Boolean = false

    /** 靛蓝比是否已设过；用于区分首次下发、同值幂等与默认误判。 */
    private var indigoSet: Boolean = false

    /** 降级置位：发生过 clamped / muddy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkblueblack2Event): Blueblack2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkblueblack2Event.SetCarbon -> onSetCarbon(event.n)
            is Inkblueblack2Event.SetIndigo -> onSetIndigo(event.v)
            is Inkblueblack2Event.Reset -> onReset()
        }
    }

    private fun onSetCarbon(raw: Int): Blueblack2State {
        if (stage == Inkblueblack2Stage.Failed) {
            return reject()
        }
        val stored = carbon
        if (carbonSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkblueblack2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < CARBON_MIN || raw > CARBON_MAX
        carbon = raw.coerceIn(CARBON_MIN, CARBON_MAX)
        carbonSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Inkblueblack2Mark.CLAMPED else Inkblueblack2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetIndigo(raw: Float): Blueblack2State {
        if (stage == Inkblueblack2Stage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("靛蓝比例含非有限浮点值：$raw")
            return state
        }
        if (!carbonSet) {
            return reject()
        }
        if (indigoSet && raw == indigo) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkblueblack2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val wasMurky = indigoSet && indigo > MUDDY_ABOVE
        val clamped = raw < INDIGO_MIN || raw > INDIGO_MAX
        indigo = raw.coerceIn(INDIGO_MIN, INDIGO_MAX)
        indigoSet = true
        val muddy = indigo > MUDDY_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (muddy && !wasMurky) {
            degraded = true
            stats = stats.copy(muddyCount = stats.muddyCount + 1)
        }
        lastMark = when {
            muddy -> Inkblueblack2Mark.MUDDY
            clamped -> Inkblueblack2Mark.CLAMPED
            else -> Inkblueblack2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Blueblack2State {
        carbon = null
        indigo = 0f
        carbonSet = false
        indigoSet = false
        degraded = false
        reason = null
        stage = Inkblueblack2Stage.Empty
        lastMark = Inkblueblack2Mark.PLAIN
        return publish()
    }

    /** 午夜调：碳黑/22×0.6 + 靛蓝比×0.4，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun midnightOf(): Float {
        val carbonPart = (carbon ?: 0) / CARBON_MAX.toFloat() * WEIGHT_CARBON
        val indigoPart = indigo * WEIGHT_INDIGO
        val raw = min(1f, carbonPart + indigoPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 发浊：靛蓝比严格大于 0.9，且靛蓝比已成功设过（判据④；未设不按默认值误判）。 */
    private fun muddyOf(): Boolean = indigoSet && indigo > MUDDY_ABOVE

    private fun refreshStage() {
        if (stage == Inkblueblack2Stage.Failed) {
            return
        }
        stage = when {
            !carbonSet -> Inkblueblack2Stage.Empty
            degraded -> Inkblueblack2Stage.Degraded
            else -> Inkblueblack2Stage.Ready
        }
    }

    private fun reject(): Blueblack2State {
        lastMark = Inkblueblack2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inkblueblack2Stage.Failed
        lastMark = Inkblueblack2Mark.INVALID
    }

    private fun publish(): Blueblack2State {
        val spec = Blueblack2Spec(carbon = carbon ?: 0, indigoRatio = indigo)
        state = Blueblack2State(spec = spec, midnight = midnightOf(), muddy = muddyOf())
        return state
    }
}
