package io.legado.app.core.host.inkheliotrope2

import kotlin.math.min

import io.legado.app.core.host.inkheliotrope2.Heliotrope2Spec
import io.legado.app.core.host.inkheliotrope2.Heliotrope2State
import io.legado.app.core.host.inkheliotrope2.InkHeliotrope2Stats
import io.legado.app.core.host.inkheliotrope2.Inkheliotrope2Event
import io.legado.app.core.host.inkheliotrope2.Inkheliotrope2Mark
import io.legado.app.core.host.inkheliotrope2.Inkheliotrope2Stage

/**
 * 天芥紫状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，花瓣 / 品红比钳制与
 * 发淡判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① petals 钳到 [0, 16]，越界计 clamped。
 * - ② magentaRatio 钳到 [0, 1]，非有限值落 Failed，计 invalid。
 * - ③ lilac = 花瓣/16×0.6 + 品红比×0.4，取 min(1) 后钳到 [0,1]。
 * - ④ magentaRatio > 0.85f 时 washed=true，计 washed；0.85 不判。
 * - ⑤ 同花瓣 / 品红比重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 品红比在花瓣未设时被拒，计 rejected；四态 Ready / Degraded / Empty / Failed。
 *
 * 幂等口径（D5）：守卫按本维原始入参 + 已设标志比对，不拿钳制后回读值比对默认/下限。
 */
class InkHeliotrope2Host {

    private companion object {
        /** 花瓣数下限（判据①）。 */
        const val PETALS_MIN = 0

        /** 花瓣数上限（判据①）。 */
        const val PETALS_MAX = 16

        /** 品红比下限（判据②）。 */
        const val MAGENTA_MIN = 0f

        /** 品红比上限（判据②）。 */
        const val MAGENTA_MAX = 1f

        /** 发淡阈值：品红比严格大于此值判 washed（判据④）。 */
        const val WASHED_ABOVE = 0.85f

        /** 花瓣折合丁香调权重（判据③）。 */
        const val WEIGHT_PETALS = 0.6f

        /** 品红比折合丁香调权重（判据③）。 */
        const val WEIGHT_MAGENTA = 0.4f
    }

    /** 当前天芥紫快照（不可变，外部只读）；未设花瓣时规格为零值。 */
    var state: Heliotrope2State = Heliotrope2State(
        spec = Heliotrope2Spec(petals = 0, magentaRatio = 0f),
        lilac = 0f,
        washed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkheliotrope2Stage = Inkheliotrope2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkheliotrope2Mark = Inkheliotrope2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkHeliotrope2Stats = InkHeliotrope2Stats.Empty
        private set

    /** 当前花瓣数；null 表示未设花瓣（Empty）。 */
    private var petals: Int? = null

    /** 当前品红比（判据②）。 */
    private var magenta: Float = 0f

    /** 是否已设过花瓣；未设落 Empty（判据⑥）。 */
    private var petalsSet: Boolean = false

    /** 品红比是否已设过；用于区分首次下发、同值幂等与默认误判。 */
    private var magentaSet: Boolean = false

    /** 上一条原始花瓣数；幂等守卫按 raw 入参比对（判据⑤）。 */
    private var lastRawPetal: Int? = null

    /** 降级置位：发生过 clamped / washed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkheliotrope2Event): Heliotrope2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkheliotrope2Event.SetPetals -> onSetPetals(event.n)
            is Inkheliotrope2Event.SetMagenta -> onSetMagenta(event.v)
            is Inkheliotrope2Event.Reset -> onReset()
        }
    }

    private fun onSetPetals(raw: Int): Heliotrope2State {
        if (stage == Inkheliotrope2Stage.Failed) {
            return reject()
        }
        if (petalsSet && lastRawPetal != null && raw == lastRawPetal) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkheliotrope2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < PETALS_MIN || raw > PETALS_MAX
        petals = raw.coerceIn(PETALS_MIN, PETALS_MAX)
        petalsSet = true
        lastRawPetal = raw
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Inkheliotrope2Mark.CLAMPED else Inkheliotrope2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMagenta(raw: Float): Heliotrope2State {
        if (stage == Inkheliotrope2Stage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("品红比含非有限浮点值：$raw")
            return state
        }
        if (!petalsSet) {
            return reject()
        }
        if (magentaSet && raw == magenta) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkheliotrope2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        // 判据④：只在 false→true 跃迁时落一次坏账，同态不双计；旧值须在状态变更前取。
        val wasWashed = washedOf()
        val clamped = raw < MAGENTA_MIN || raw > MAGENTA_MAX
        magenta = raw.coerceIn(MAGENTA_MIN, MAGENTA_MAX)
        magentaSet = true
        val washedNow = magenta > WASHED_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (washedNow) {
            degraded = true
            if (!wasWashed) {
                stats = stats.copy(washedCount = stats.washedCount + 1)
            }
        }
        lastMark = when {
            washedNow -> Inkheliotrope2Mark.WASHED
            clamped -> Inkheliotrope2Mark.CLAMPED
            else -> Inkheliotrope2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Heliotrope2State {
        petals = null
        magenta = 0f
        petalsSet = false
        magentaSet = false
        lastRawPetal = null
        degraded = false
        reason = null
        stage = Inkheliotrope2Stage.Empty
        lastMark = Inkheliotrope2Mark.PLAIN
        return publish()
    }

    /** 丁香调：花瓣/16×0.6 + 品红比×0.4，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun lilacOf(): Float {
        val petalsPart = (petals ?: 0) / PETALS_MAX.toFloat() * WEIGHT_PETALS
        val magentaPart = magenta * WEIGHT_MAGENTA
        val raw = min(1f, petalsPart + magentaPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 发淡：品红比严格大于 0.85，且品红比已成功设过（判据④；未设不按默认值误判）。 */
    private fun washedOf(): Boolean = magentaSet && magenta > WASHED_ABOVE

    private fun refreshStage() {
        if (stage == Inkheliotrope2Stage.Failed) {
            return
        }
        stage = when {
            !petalsSet -> Inkheliotrope2Stage.Empty
            degraded -> Inkheliotrope2Stage.Degraded
            else -> Inkheliotrope2Stage.Ready
        }
    }

    private fun reject(): Heliotrope2State {
        lastMark = Inkheliotrope2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inkheliotrope2Stage.Failed
        lastMark = Inkheliotrope2Mark.INVALID
    }

    private fun publish(): Heliotrope2State {
        val spec = Heliotrope2Spec(petals = petals ?: 0, magentaRatio = magenta)
        state = Heliotrope2State(spec = spec, lilac = lilacOf(), washed = washedOf())
        return state
    }
}
