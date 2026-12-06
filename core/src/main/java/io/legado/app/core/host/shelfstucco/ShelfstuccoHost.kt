package io.legado.app.core.host.shelfstucco

import io.legado.app.core.host.shelfstucco.StuccoSpec
import io.legado.app.core.host.shelfstucco.StuccoState
import io.legado.app.core.host.shelfstucco.ShelfstuccoEvent
import io.legado.app.core.host.shelfstucco.ShelfstuccoMark
import io.legado.app.core.host.shelfstucco.ShelfstuccoStage
import io.legado.app.core.host.shelfstucco.ShelfstuccoStats
import kotlin.math.abs
import kotlin.math.min

/**
 * 灰泥饰面状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，厚度 / 砂灰比钳制、
 * 附着力折算与起壳判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① plasterThicknessMm 钳到 [1, 30]，越界计 clamped。
 * - ② sandRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ adhesion = min(1, 厚度/30×0.4 + (1 − |砂灰比−0.5|/1.0)×0.6)，钳到 [0, 1]。
 * - ④ plasterThicknessMm > 24 时 shelling=true，计 shelling。
 * - ⑤ 同厚同砂幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / shelling）/ Empty（未设灰厚）/ Failed。
 */
class ShelfstuccoHost {

    private companion object {
        /** 灰浆厚度下限（毫米，判据①）。 */
        const val THICK_MIN = 1f

        /** 灰浆厚度上限（毫米，判据①）。 */
        const val THICK_MAX = 30f

        /** 厚度折算基准：30mm 时厚度项为 1（判据③）。 */
        const val THICK_BASE = 30f

        /** 砂灰比下限（判据②）。 */
        const val SAND_MIN = 0f

        /** 砂灰比上限（判据②）。 */
        const val SAND_MAX = 1f

        /** 厚度项权重（判据③）。 */
        const val THICK_WEIGHT = 0.4f

        /** 砂灰项权重（判据③）。 */
        const val SAND_WEIGHT = 0.6f

        /** 附着力下限（判据③）。 */
        const val ADH_MIN = 0f

        /** 附着力上限（判据③）。 */
        const val ADH_MAX = 1f

        /** 起壳厚度闸门：厚度严格大于 24mm 才计入（判据④）。 */
        const val SHELL_GATE = 24f

        /** 砂灰比折算中点：0.5 时砂灰项取满（判据③）。 */
        const val SAND_MID = 0.5f
    }

    /** 当前饰面快照（不可变，外部只读）。 */
    var state: StuccoState = StuccoState(
        spec = StuccoSpec(plasterThicknessMm = THICK_MIN, sandRatio = SAND_MIN),
        adhesion = 0f,
        shelling = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfstuccoStage = ShelfstuccoStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfstuccoMark = ShelfstuccoMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfstuccoStats = ShelfstuccoStats.Empty
        private set

    /** 当前灰浆厚度（已钳制）。 */
    private var thick: Float = THICK_MIN

    /** 当前砂灰比（已钳制）。 */
    private var sand: Float = SAND_MIN

    /** 是否已设灰厚（判据⑥ Empty 口径）。 */
    private var thickKnown: Boolean = false

    /** 当前起壳标记（快照回读）。 */
    private var shelling: Boolean = false

    /** 当前附着力（快照回读）。 */
    private var adhesion: Float = 0f

    /** 上一条原始厚度；用于判据⑤幂等比对。 */
    private var rawThick: Float? = null

    /** 上一条原始砂灰比；用于判据⑤幂等比对。 */
    private var rawSand: Float? = null

    /** 降级置位：发生过 clamped / shelling 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfstuccoEvent): StuccoState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfstuccoEvent.SetThickness -> onSetThickness(event.t)
            is ShelfstuccoEvent.SetSand -> onSetSand(event.r)
            ShelfstuccoEvent.Reset -> onReset()
        }
    }

    private fun onSetThickness(t: Float): StuccoState {
        if (stage == ShelfstuccoStage.Failed) {
            return reject()
        }
        if (t.isNaN() || t.isInfinite()) {
            fail("灰浆厚度非有限值：$t")
            return state
        }
        thickKnown = true

        // 判据⑤：连续同厚同砂幂等，早退不改状态，避免重复累加起壳 / 钳制计数。
        val idempotent = rawThick != null && rawThick == t && rawSand != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfstuccoMark.IDEMPOTENT
            return publish()
        }

        val clamped = t < THICK_MIN || t > THICK_MAX
        thick = t.coerceIn(THICK_MIN, THICK_MAX)
        rawThick = t

        recomputeAdhesion()
        shelling = thick > SHELL_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfstuccoMark.CLAMPED
            }
            shelling -> {
                degraded = true
                stats = stats.copy(shellingCount = stats.shellingCount + 1)
                lastMark = ShelfstuccoMark.SHELLING
            }
            else -> lastMark = ShelfstuccoMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSand(r: Float): StuccoState {
        if (stage == ShelfstuccoStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("砂灰比非有限值：$r")
            return state
        }
        // 判据⑥：未设灰厚时砂灰比上报被拒，快照保持 Empty。
        if (!thickKnown) {
            return reject()
        }

        // 判据⑤：连续同砂同厚幂等，早退不改状态。
        val idempotent = rawThick != null && rawSand != null && rawSand == r
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfstuccoMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < SAND_MIN || r > SAND_MAX
        sand = r.coerceIn(SAND_MIN, SAND_MAX)
        rawSand = r

        recomputeAdhesion()
        // 起壳只由厚度闸门决定：砂灰事件只回读快照标记，不重复累计起壳计数，避免同态双计。
        shelling = thick > SHELL_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfstuccoMark.CLAMPED
        } else {
            lastMark = ShelfstuccoMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：附着力 = min(1, 厚度/30×0.4 + (1 − |砂灰比−0.5|/1.0)×0.6)，再钳到 [0, 1]。 */
    private fun recomputeAdhesion() {
        val thickPart = thick / THICK_BASE * THICK_WEIGHT
        val sandPart = (1 - abs(sand - SAND_MID) / 1.0f) * SAND_WEIGHT
        val rawAdh = thickPart + sandPart
        adhesion = min(ADH_MAX, rawAdh.coerceIn(ADH_MIN, ADH_MAX))
    }

    private fun onReset(): StuccoState {
        thick = THICK_MIN
        sand = SAND_MIN
        thickKnown = false
        shelling = false
        adhesion = 0f
        rawThick = null
        rawSand = null
        degraded = false
        stage = ShelfstuccoStage.Empty
        reason = null
        lastMark = ShelfstuccoMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfstuccoStage.Failed) {
            return
        }
        stage = when {
            !thickKnown -> ShelfstuccoStage.Empty
            degraded -> ShelfstuccoStage.Degraded
            else -> ShelfstuccoStage.Ready
        }
    }

    private fun reject(): StuccoState {
        lastMark = ShelfstuccoMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfstuccoStage.Failed
        lastMark = ShelfstuccoMark.INVALID
    }

    private fun publish(): StuccoState {
        state = StuccoState(
            spec = StuccoSpec(plasterThicknessMm = thick, sandRatio = sand),
            adhesion = adhesion,
            shelling = shelling,
        )
        return state
    }
}
