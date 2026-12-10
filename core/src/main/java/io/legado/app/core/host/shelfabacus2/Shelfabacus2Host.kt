package io.legado.app.core.host.shelfabacus2

import io.legado.app.core.host.shelfabacus2.Abacus2Spec
import io.legado.app.core.host.shelfabacus2.Abacus2State
import io.legado.app.core.host.shelfabacus2.Shelfabacus2Event
import io.legado.app.core.host.shelfabacus2.Shelfabacus2Mark
import io.legado.app.core.host.shelfabacus2.Shelfabacus2Stage
import io.legado.app.core.host.shelfabacus2.Shelfabacus2Stats
import kotlin.math.min

/**
 * 算盘板状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，盘面宽 / 格数钳制与
 * 稀疏判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① panelMm 钳到 [100, 900]，越界计 clamped。
 * - ② coffers 钳到 [1, 9]，越界计 clamped。
 * - ③ spread = min(1, 盘面宽/900×0.5 + 格数/9×0.5)，再钳到 [0,1]。
 * - ④ coffers < 3 时 gappy=true，计 gappy（3 不判）。
 * - ⑤ 同盘面宽 / 格数重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped/gappy）/ Empty（未设盘面）/ Failed。
 */
class Shelfabacus2Host {

    private companion object {
        /** 盘面宽下限（判据①）。 */
        const val PANEL_MIN = 100

        /** 盘面宽上限（判据①）。 */
        const val PANEL_MAX = 900

        /** 格数下限（判据②）。 */
        const val COFFER_MIN = 1

        /** 格数上限（判据②）。 */
        const val COFFER_MAX = 9

        /** 稀疏阈值：格数严格小于此值判 gappy（判据④）。 */
        const val GAPPY_BELOW = 3

        /** 盘面宽折合铺展度权重（判据③）。 */
        const val WEIGHT_PANEL = 0.5f

        /** 格数折合铺展度权重（判据③）。 */
        const val WEIGHT_COFFER = 0.5f

        /** 盘面宽折算满额（判据③）。 */
        const val PANEL_DENOM = 900f

        /** 格数折算满额（判据③）。 */
        const val COFFER_DENOM = 9f
    }

    /** 当前算盘板快照（不可变，外部只读）；未设盘面时规格为零值。 */
    var state: Abacus2State = Abacus2State(
        spec = Abacus2Spec(panelMm = 0, coffers = 0),
        spread = 0f,
        gappy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfabacus2Stage = Shelfabacus2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfabacus2Mark = Shelfabacus2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfabacus2Stats = Shelfabacus2Stats.Empty
        private set

    /** 当前盘面宽；null 表示未设盘面（Empty）。 */
    private var panel: Int? = null

    /** 当前格数（判据②）。 */
    private var coffers: Int = 0

    /** 是否已设过盘面；未设落 Empty（判据⑥）。 */
    private var panelSet: Boolean = false

    /** 格数是否已设过；用于区分首次下发与同值幂等。 */
    private var coffersSet: Boolean = false

    /** 降级置位：发生过 clamped / gappy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfabacus2Event): Abacus2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfabacus2Event.SetPanel -> onSetPanel(event.mm)
            is Shelfabacus2Event.SetCoffers -> onSetCoffers(event.n)
            is Shelfabacus2Event.Reset -> onReset()
        }
    }

    private fun onSetPanel(raw: Int): Abacus2State {
        if (stage == Shelfabacus2Stage.Failed) {
            return reject()
        }
        val stored = panel
        if (panelSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfabacus2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < PANEL_MIN || raw > PANEL_MAX
        panel = raw.coerceIn(PANEL_MIN, PANEL_MAX)
        panelSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Shelfabacus2Mark.CLAMPED else Shelfabacus2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCoffers(raw: Int): Abacus2State {
        if (stage == Shelfabacus2Stage.Failed) {
            return reject()
        }
        if (!panelSet) {
            return reject()
        }
        if (coffersSet && raw == coffers) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfabacus2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < COFFER_MIN || raw > COFFER_MAX
        coffers = raw.coerceIn(COFFER_MIN, COFFER_MAX)
        coffersSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (gappyOf()) {
            degraded = true
            stats = stats.copy(gappyCount = stats.gappyCount + 1)
        }
        lastMark = when {
            gappyOf() -> Shelfabacus2Mark.GAPPY
            clamped -> Shelfabacus2Mark.CLAMPED
            else -> Shelfabacus2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Abacus2State {
        panel = null
        coffers = 0
        panelSet = false
        coffersSet = false
        degraded = false
        reason = null
        stage = Shelfabacus2Stage.Empty
        lastMark = Shelfabacus2Mark.PLAIN
        return publish()
    }

    /** 铺展度：盘面宽/900×0.5 + 格数/9×0.5，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun spreadOf(): Float {
        if (!panelSet) {
            return 0f
        }
        val panelPart = (panel ?: 0).toFloat() / PANEL_DENOM * WEIGHT_PANEL
        val cofferPart = coffers.toFloat() / COFFER_DENOM * WEIGHT_COFFER
        val raw = min(1f, panelPart + cofferPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 稀疏：格数已设且严格小于 3（判据④）。 */
    private fun gappyOf(): Boolean = coffersSet && coffers < GAPPY_BELOW

    private fun refreshStage() {
        if (stage == Shelfabacus2Stage.Failed) {
            return
        }
        stage = when {
            !panelSet -> Shelfabacus2Stage.Empty
            degraded -> Shelfabacus2Stage.Degraded
            else -> Shelfabacus2Stage.Ready
        }
    }

    private fun reject(): Abacus2State {
        lastMark = Shelfabacus2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Shelfabacus2Stage.Failed
        lastMark = Shelfabacus2Mark.INVALID
    }

    private fun publish(): Abacus2State {
        val spec = Abacus2Spec(panelMm = panel ?: 0, coffers = coffers)
        state = Abacus2State(spec = spec, spread = spreadOf(), gappy = gappyOf())
        return state
    }
}
