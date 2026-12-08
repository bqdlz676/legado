package io.legado.app.core.host.inklogwood2

import kotlin.math.min

import io.legado.app.core.host.inklogwood2.Inklogwood2Event
import io.legado.app.core.host.inklogwood2.Inklogwood2Mark
import io.legado.app.core.host.inklogwood2.Inklogwood2Stage
import io.legado.app.core.host.inklogwood2.InkLogwood2Stats
import io.legado.app.core.host.inklogwood2.Logwood2Spec
import io.legado.app.core.host.inklogwood2.Logwood2State

/**
 * 苏木状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，木片 / 红比钳制与
 * 浮粉判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① chips 钳到 [0, 16]，越界计 clamped。
 * - ② hematinRatio 钳到 [0, 1]，越界计 clamped；未设木片时 SetHematin 拒入。
 * - ③ maroon = 木片/16×0.6 + 红比×0.4，取 min(1) 后钳到 [0,1]。
 * - ④ hematinRatio < 0.24 时 chalky=true，计 chalky（0.24 不判）。
 * - ⑤ 非有限浮点（NaN / Inf）落 Failed，计 INVALID。
 * - ⑥ 同木片 / 同红比重复下发幂等，计 idempotent，不改状态。
 */
class InkLogwood2Host {

    private companion object {
        /** 木片数下限（判据①）。 */
        const val CHIPS_MIN = 0

        /** 木片数上限（判据①）。 */
        const val CHIPS_MAX = 16

        /** 苏木红比下限（判据②）。 */
        const val HEM_MIN = 0f

        /** 苏木红比上限（判据②）。 */
        const val HEM_MAX = 1f

        /** 浮粉阈值：红比严格小于此值判 chalky（判据④）。 */
        const val CHALKY_BELOW = 0.24f

        /** 木片折合酒红调权重（判据③）。 */
        const val WEIGHT_CHIPS = 0.6f

        /** 红比折合酒红调权重（判据③）。 */
        const val WEIGHT_HEM = 0.4f
    }

    /** 当前苏木快照（不可变，外部只读）；未设木片时规格为零值。 */
    var state: Logwood2State = Logwood2State(
        spec = Logwood2Spec(chips = 0, hematinRatio = 0f),
        maroon = 0f,
        chalky = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inklogwood2Stage = Inklogwood2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inklogwood2Mark = Inklogwood2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkLogwood2Stats = InkLogwood2Stats.Empty
        private set

    /** 当前木片数；null 表示未设木片（Empty）。 */
    private var chips: Int? = null

    /** 当前苏木红比（判据②）。 */
    private var hematin: Float = 0f

    /** 是否已设过木片；未设落 Empty（判据⑥）。 */
    private var chipsSet: Boolean = false

    /** 红比是否已设过；浮粉守卫，避免首字段刚设、次字段仍默认时误判（二阶教训 W586）。 */
    private var hematinSet: Boolean = false

    /** 降级置位：发生过 clamped / chalky 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inklogwood2Event): Logwood2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inklogwood2Event.SetChips -> onSetChips(event.n)
            is Inklogwood2Event.SetHematin -> onSetHematin(event.v)
            is Inklogwood2Event.Reset -> onReset()
        }
    }

    private fun onSetChips(raw: Int): Logwood2State {
        if (stage == Inklogwood2Stage.Failed) {
            return reject()
        }
        val stored = chips
        if (chipsSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inklogwood2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < CHIPS_MIN || raw > CHIPS_MAX
        chips = raw.coerceIn(CHIPS_MIN, CHIPS_MAX)
        chipsSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Inklogwood2Mark.CLAMPED else Inklogwood2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetHematin(raw: Float): Logwood2State {
        if (stage == Inklogwood2Stage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("苏木红比含非有限浮点值：$raw")
            return state
        }
        // 判据②：红比须后于木片设置；未设木片先下发红比，拒入不改状态。
        if (!chipsSet) {
            return reject()
        }
        if (hematinSet && raw == hematin) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inklogwood2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < HEM_MIN || raw > HEM_MAX
        hematin = raw.coerceIn(HEM_MIN, HEM_MAX)
        hematinSet = true
        val chalky = hematin < CHALKY_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (chalky) {
            degraded = true
            stats = stats.copy(chalkyCount = stats.chalkyCount + 1)
        }
        lastMark = when {
            chalky -> Inklogwood2Mark.CHALKY
            clamped -> Inklogwood2Mark.CLAMPED
            else -> Inklogwood2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Logwood2State {
        chips = null
        hematin = 0f
        chipsSet = false
        hematinSet = false
        degraded = false
        reason = null
        stage = Inklogwood2Stage.Empty
        lastMark = Inklogwood2Mark.PLAIN
        return publish()
    }

    /** 酒红调：木片/16×0.6 + 红比×0.4，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun maroonOf(): Float {
        val chipsPart = (chips ?: 0).toFloat() / CHIPS_MAX.toFloat() * WEIGHT_CHIPS
        val hemPart = hematin * WEIGHT_HEM
        val raw = min(1f, chipsPart + hemPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 浮粉：红比严格小于 0.24，且红比确已设置（判据④）。 */
    private fun chalkyOf(): Boolean = hematinSet && hematin < CHALKY_BELOW

    private fun refreshStage() {
        if (stage == Inklogwood2Stage.Failed) {
            return
        }
        stage = when {
            !chipsSet -> Inklogwood2Stage.Empty
            degraded -> Inklogwood2Stage.Degraded
            else -> Inklogwood2Stage.Ready
        }
    }

    private fun reject(): Logwood2State {
        lastMark = Inklogwood2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inklogwood2Stage.Failed
        lastMark = Inklogwood2Mark.INVALID
    }

    private fun publish(): Logwood2State {
        val spec = Logwood2Spec(chips = chips ?: 0, hematinRatio = hematin)
        state = Logwood2State(spec = spec, maroon = maroonOf(), chalky = chalkyOf())
        return state
    }
}
