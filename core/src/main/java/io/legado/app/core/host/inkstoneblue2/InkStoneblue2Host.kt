package io.legado.app.core.host.inkstoneblue2

import kotlin.math.min

import io.legado.app.core.host.inkstoneblue2.Inkstoneblue2Event
import io.legado.app.core.host.inkstoneblue2.Inkstoneblue2Mark
import io.legado.app.core.host.inkstoneblue2.Inkstoneblue2Stage
import io.legado.app.core.host.inkstoneblue2.Inkstoneblue2Stats
import io.legado.app.core.host.inkstoneblue2.Stoneblue2Spec
import io.legado.app.core.host.inkstoneblue2.Stoneblue2State

/**
 * 石青蓝状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，矿份 / 石青比钳制、
 * 青灰调折算与显粒判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① mineral 钳到 [0, 20]，越界计 clamped。
 * - ② azuriteRatio 钳到 [0, 1]；NaN / 无穷大落 Failed 计 INVALID。
 * - ③ slate = 矿份/20×0.6 + 石青比×0.4，取 min(1) 后钳到 [0,1]。
 * - ④ azuriteRatio < 0.18f 时 grainy=true，计 grainy（0.18 不判）。
 * - ⑤ 同矿份 / 石青比重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / grainy）/ Empty（未设矿份）/ Failed。
 */
class InkStoneblue2Host {

    private companion object {
        /** 矿份下限（判据①）。 */
        const val MINERAL_MIN = 0

        /** 矿份上限（判据①）。 */
        const val MINERAL_MAX = 20

        /** 石青比下限（判据②）。 */
        const val AZURITE_MIN = 0f

        /** 石青比上限（判据②）。 */
        const val AZURITE_MAX = 1f

        /** 显粒阈值：石青比严格小于该值判 grainy（判据④）。 */
        const val GRAINY_BELOW = 0.18f

        /** 矿份满额数（判据③）。 */
        const val MINERAL_FULL = 20f

        /** 矿份折算青灰调权重（判据③）。 */
        const val WEIGHT_MINERAL = 0.6f

        /** 石青比折算青灰调权重（判据③）。 */
        const val WEIGHT_AZURITE = 0.4f
    }

    /** 当前配色快照（不可变，外部只读）；未设矿份时规格为零值。 */
    var state: Stoneblue2State = Stoneblue2State(
        spec = Stoneblue2Spec(mineral = 0, azuriteRatio = 0f),
        slate = 0f,
        grainy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkstoneblue2Stage = Inkstoneblue2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkstoneblue2Mark = Inkstoneblue2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkstoneblue2Stats = Inkstoneblue2Stats.Empty
        private set

    /** 当前矿份；null 表示未设矿份（Empty）。 */
    private var mineral: Int? = null

    /** 当前石青比（判据②）。 */
    private var azurite: Float = 0f

    /** 是否已设矿份（判据⑥ Empty 口径）。 */
    private var mineralSet: Boolean = false

    /** 石青比是否已设过；用于显粒判定守卫与同值幂等区分。 */
    private var azuriteSet: Boolean = false

    /** 上一条原始矿份；用于判据⑤幂等比对。 */
    private var rawMineral: Int? = null

    /** 上一条原始石青比；用于判据⑤幂等比对。 */
    private var rawAzurite: Float? = null

    /** 降级置位：发生过 clamped / grainy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkstoneblue2Event): Stoneblue2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkstoneblue2Event.SetMineral -> onSetMineral(event.n)
            is Inkstoneblue2Event.SetAzurite -> onSetAzurite(event.v)
            Inkstoneblue2Event.Reset -> onReset()
        }
    }

    private fun onSetMineral(raw: Int): Stoneblue2State {
        if (stage == Inkstoneblue2Stage.Failed) {
            return reject()
        }

        // 判据⑤：连续同矿份同石青比幂等，早退不改状态。
        val idempotent = rawMineral != null && rawMineral == raw && rawAzurite != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkstoneblue2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }

        val clamped = raw < MINERAL_MIN || raw > MINERAL_MAX
        mineral = raw.coerceIn(MINERAL_MIN, MINERAL_MAX)
        rawMineral = raw
        mineralSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Inkstoneblue2Mark.CLAMPED else Inkstoneblue2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAzurite(raw: Float): Stoneblue2State {
        if (stage == Inkstoneblue2Stage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("石青比含非有限浮点值：$raw")
            return state
        }
        // 判据⑥：未设矿份时石青比上报被拒，快照保持 Empty。
        if (!mineralSet) {
            return reject()
        }

        // 判据⑤：连续同石青比同矿份幂等，早退不改状态。
        val idempotent = rawAzurite != null && rawAzurite == raw && rawMineral != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkstoneblue2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }

        val clamped = raw < AZURITE_MIN || raw > AZURITE_MAX
        azurite = raw.coerceIn(AZURITE_MIN, AZURITE_MAX)
        rawAzurite = raw
        azuriteSet = true
        val grainy = grainyOf()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (grainy) {
            degraded = true
            stats = stats.copy(grainyCount = stats.grainyCount + 1)
        }
        lastMark = when {
            grainy -> Inkstoneblue2Mark.GRAINY
            clamped -> Inkstoneblue2Mark.CLAMPED
            else -> Inkstoneblue2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Stoneblue2State {
        mineral = null
        azurite = 0f
        mineralSet = false
        azuriteSet = false
        rawMineral = null
        rawAzurite = null
        degraded = false
        reason = null
        stage = Inkstoneblue2Stage.Empty
        lastMark = Inkstoneblue2Mark.PLAIN
        return publish()
    }

    /** 青灰调：矿份/20×0.6 + 石青比×0.4，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun slateOf(): Float {
        val mineralPart = (mineral ?: 0).toFloat() / MINERAL_FULL * WEIGHT_MINERAL
        val azuritePart = azurite * WEIGHT_AZURITE
        val rawValue = min(1f, mineralPart + azuritePart)
        return rawValue.coerceIn(0f, 1f)
    }

    /** 显粒：石青比严格小于 0.18；石青比未设前守卫回读 false（判据④）。 */
    private fun grainyOf(): Boolean = azuriteSet && azurite < GRAINY_BELOW

    private fun refreshStage() {
        if (stage == Inkstoneblue2Stage.Failed) {
            return
        }
        stage = when {
            !mineralSet -> Inkstoneblue2Stage.Empty
            degraded -> Inkstoneblue2Stage.Degraded
            else -> Inkstoneblue2Stage.Ready
        }
    }

    private fun reject(): Stoneblue2State {
        lastMark = Inkstoneblue2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inkstoneblue2Stage.Failed
        lastMark = Inkstoneblue2Mark.INVALID
    }

    private fun publish(): Stoneblue2State {
        val spec = Stoneblue2Spec(mineral = mineral ?: 0, azuriteRatio = azurite)
        val slate = if (azuriteSet) slateOf() else 0f
        state = Stoneblue2State(spec = spec, slate = slate, grainy = grainyOf())
        return state
    }
}
