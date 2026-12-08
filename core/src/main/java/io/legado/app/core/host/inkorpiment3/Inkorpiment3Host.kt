package io.legado.app.core.host.inkorpiment3

import io.legado.app.core.host.inkorpiment3.Inkorpiment3Event
import io.legado.app.core.host.inkorpiment3.Inkorpiment3Mark
import io.legado.app.core.host.inkorpiment3.Inkorpiment3Stage
import io.legado.app.core.host.inkorpiment3.Inkorpiment3Stats
import io.legado.app.core.host.inkorpiment3.Orpiment3Spec
import io.legado.app.core.host.inkorpiment3.Orpiment3State

/**
 * 雌黄状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，粒份 / 硫比钳制与发秽判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① grain 钳到 [0, 20]，越界计 clamped。
 * - ② sulfurRatio 钳到 [0, 1]，越界计 clamped；NaN / Inf 落 Failed。
 * - ③ gold = min(1, 粒份/20×0.6 + 硫比×0.4)，钳到 [0,1]。
 * - ④ sulfurRatio > 0.75f 时 grimy=true，计 grimy（0.75 不判）。
 * - ⑤ 同一 (grain, sulfurRatio) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / grimy）/ Empty（未设粒份）/ Failed。
 * - ⑦ 未设粒份时硫比动作被拒，计 rejected。
 */
class Inkorpiment3Host {

    private companion object {
        /** 粒份下限（判据①）。 */
        const val GRAIN_MIN = 0

        /** 粒份上限（判据①）。 */
        const val GRAIN_MAX = 20

        /** 硫比下限（判据②）。 */
        const val SULFUR_MIN = 0f

        /** 硫比上限（判据②）。 */
        const val SULFUR_MAX = 1f

        /** 发秽阈值：硫比严格大于此值判 grimy（判据④）。 */
        const val GRIMY_ABOVE = 0.75f

        /** 粒份折合金黄调权重（判据③）。 */
        const val WEIGHT_GRAIN = 0.6f

        /** 硫比折合金黄调权重（判据③）。 */
        const val WEIGHT_SULFUR = 0.4f

        /** 粒份归一满量程（判据③）。 */
        const val GRAIN_FULL = 20f
    }

    /** 当前雌黄快照（不可变，外部只读）；未设粒份时规格为下限值。 */
    var state: Orpiment3State = Orpiment3State(
        spec = Orpiment3Spec(grain = GRAIN_MIN, sulfurRatio = SULFUR_MIN),
        gold = 0f,
        grimy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkorpiment3Stage = Inkorpiment3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkorpiment3Mark = Inkorpiment3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkorpiment3Stats = Inkorpiment3Stats.Empty
        private set

    /** 粒份是否已设置；未设置落 Empty（判据⑥）。 */
    private var grainSet: Boolean = false

    /** 当前归一后的粒份。 */
    private var grain: Int = GRAIN_MIN

    /** 当前归一后的硫比。 */
    private var sulfur: Float = SULFUR_MIN

    /** 上一条原始粒份；幂等按原始入参比对（判据⑤）。 */
    private var rawGrain: Int? = null

    /** 上一条原始硫比；幂等按原始入参比对（判据⑤）。 */
    private var rawSulfur: Float? = null

    /** 当前金黄调。 */
    private var gold: Float = 0f

    /** 当前是否发秽。 */
    private var grimy: Boolean = false

    /** 降级置位：发生过 clamped / grimy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkorpiment3Event): Orpiment3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkorpiment3Event.SetGrain -> onSetGrain(event.n)
            is Inkorpiment3Event.SetSulfur -> onSetSulfur(event.v)
            Inkorpiment3Event.Reset -> onReset()
        }
    }

    private fun onSetGrain(n: Int): Orpiment3State {
        if (stage == Inkorpiment3Stage.Failed) {
            return reject()
        }
        val clamped = n < GRAIN_MIN || n > GRAIN_MAX
        val grainClamped = n.coerceIn(GRAIN_MIN, GRAIN_MAX)
        // 判据⑤：同粒份同硫比重复提交幂等，按原始入参比对，钳后同值不算幂等。
        if (rawGrain != null && rawGrain == n && rawSulfur != null) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkorpiment3Mark.IDEMPOTENT
            return publish()
        }

        grain = grainClamped
        rawGrain = n
        grainSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (grimy) {
            degraded = true
            stats = stats.copy(grimyCount = stats.grimyCount + 1)
        }
        lastMark = when {
            grimy -> Inkorpiment3Mark.GRIMY
            clamped -> Inkorpiment3Mark.CLAMPED
            else -> Inkorpiment3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSulfur(v: Float): Orpiment3State {
        if (stage == Inkorpiment3Stage.Failed) {
            return reject()
        }
        // 判据②：非有限浮点输入落 Failed，不参与钳制与统计。
        if (v.isNaN() || v.isInfinite()) {
            fail("硫比含非有限浮点值：$v")
            return state
        }
        // 判据⑦：未设粒份时硫比动作被拒，快照保持空态。
        if (!grainSet) {
            return reject()
        }

        val clamped = v < SULFUR_MIN || v > SULFUR_MAX
        val sulfurClamped = v.coerceIn(SULFUR_MIN, SULFUR_MAX)
        // 判据⑤：同硫比同粒份重复提交幂等，按原始入参比对，钳后同值不算幂等。
        if (rawSulfur != null && rawSulfur == v && rawGrain != null) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkorpiment3Mark.IDEMPOTENT
            return publish()
        }

        sulfur = sulfurClamped
        rawSulfur = v
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (grimy) {
            degraded = true
            stats = stats.copy(grimyCount = stats.grimyCount + 1)
        }
        lastMark = when {
            grimy -> Inkorpiment3Mark.GRIMY
            clamped -> Inkorpiment3Mark.CLAMPED
            else -> Inkorpiment3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 金黄调 = 粒份/20×0.6 + 硫比×0.4，钳到 [0,1]；发秽 = 硫比 > 0.75（判据③④）。 */
    private fun recompute() {
        val grainPart = grain.toFloat() / GRAIN_FULL * WEIGHT_GRAIN
        val sulfurPart = sulfur * WEIGHT_SULFUR
        gold = minOf(1f, grainPart + sulfurPart).coerceIn(0f, 1f)
        grimy = sulfur > GRIMY_ABOVE
    }

    private fun onReset(): Orpiment3State {
        grainSet = false
        grain = GRAIN_MIN
        sulfur = SULFUR_MIN
        rawGrain = null
        rawSulfur = null
        gold = 0f
        grimy = false
        degraded = false
        stage = Inkorpiment3Stage.Empty
        reason = null
        lastMark = Inkorpiment3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inkorpiment3Stage.Failed) {
            return
        }
        stage = when {
            !grainSet -> Inkorpiment3Stage.Empty
            degraded -> Inkorpiment3Stage.Degraded
            else -> Inkorpiment3Stage.Ready
        }
    }

    private fun reject(): Orpiment3State {
        lastMark = Inkorpiment3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inkorpiment3Stage.Failed
        lastMark = Inkorpiment3Mark.INVALID
    }

    private fun publish(): Orpiment3State {
        state = Orpiment3State(
            spec = Orpiment3Spec(grain = grain, sulfurRatio = sulfur),
            gold = gold,
            grimy = grimy,
        )
        return state
    }
}
