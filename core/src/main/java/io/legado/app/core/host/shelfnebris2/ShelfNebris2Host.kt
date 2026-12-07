package io.legado.app.core.host.shelfnebris2

import io.legado.app.core.host.shelfnebris2.Nebris2Spec
import io.legado.app.core.host.shelfnebris2.Nebris2State
import io.legado.app.core.host.shelfnebris2.ShelfNebris2Event
import io.legado.app.core.host.shelfnebris2.ShelfNebris2Mark
import io.legado.app.core.host.shelfnebris2.ShelfNebris2Stage
import io.legado.app.core.host.shelfnebris2.ShelfNebris2Stats

/**
 * 兽皮饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，皮片数 / 展幅钳制与
 * 破碎判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① patch 钳到 [1, 15]，越界计 clamped。
 * - ② spanMm 钳到 [100, 900]，越界计 clamped。
 * - ③ drape = min(1, 皮片数/15×0.6 + 展幅/900×0.4)，再钳到 [0,1]。
 * - ④ spanMm < 300 时 ragged=true，计 ragged（300 不判）。
 * - ⑤ 同片数同展幅重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / ragged）/ Empty（未设片数）/ Failed。
 */
class ShelfNebris2Host {

    private companion object {
        /** 皮片数下限（判据①）。 */
        const val PATCH_MIN = 1

        /** 皮片数上限（判据①）。 */
        const val PATCH_MAX = 15

        /** 片数归一基准：15 片时片数项为 1（判据③）。 */
        const val PATCH_BASE = 15f

        /** 片数项权重（判据③）。 */
        const val PATCH_WEIGHT = 0.6f

        /** 展幅下限（判据②）。 */
        const val SPAN_MIN = 100

        /** 展幅上限（判据②）。 */
        const val SPAN_MAX = 900

        /** 展幅归一基准：900mm 时展幅项为 1（判据③）。 */
        const val SPAN_BASE = 900f

        /** 展幅项权重（判据③）。 */
        const val SPAN_WEIGHT = 0.4f

        /** 破碎闸门：展幅严格小于此值判 ragged（判据④）。 */
        const val RAGGED_BELOW = 300

        /** 垂坠感下限（判据③）。 */
        const val DRAPE_MIN = 0f

        /** 垂坠感上限（判据③）。 */
        const val DRAPE_MAX = 1f
    }

    /** 当前兽皮饰快照（不可变，外部只读）；未设片数时规格为零值。 */
    var state: Nebris2State = Nebris2State(
        spec = Nebris2Spec(patch = PATCH_MIN, spanMm = SPAN_MIN),
        drape = 0f,
        ragged = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfNebris2Stage = ShelfNebris2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfNebris2Mark = ShelfNebris2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfNebris2Stats = ShelfNebris2Stats.Empty
        private set

    /** 当前皮片数（已钳制）。 */
    private var patch: Int = PATCH_MIN

    /** 当前展幅（已钳制）。 */
    private var span: Int = SPAN_MIN

    /** 是否已设片数（判据⑥ Empty 口径）。 */
    private var patchKnown: Boolean = false

    /** 是否已设展幅；未设前不触发破碎回读，避免空数据误报。 */
    private var spanKnown: Boolean = false

    /** 当前破碎标记（快照回读）。 */
    private var ragged: Boolean = false

    /** 当前垂坠感（快照回读）。 */
    private var drape: Float = 0f

    /** 上一条原始片数；用于判据⑤幂等比对。 */
    private var rawPatch: Int? = null

    /** 上一条原始展幅；用于判据⑤幂等比对。 */
    private var rawSpan: Int? = null

    /** 降级置位：发生过 clamped / ragged 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfNebris2Event): Nebris2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfNebris2Event.SetPatch -> onSetPatch(event.n)
            is ShelfNebris2Event.SetSpan -> onSetSpan(event.mm)
            ShelfNebris2Event.Reset -> onReset()
        }
    }

    private fun onSetPatch(n: Int): Nebris2State {
        if (stage == ShelfNebris2Stage.Failed) {
            return reject()
        }

        // 判据⑤：两值均已设且片数未变才幂等，早退不改状态，避免重复累加钳制 / 破碎计数。
        val idempotent = rawPatch != null && rawPatch == n && spanKnown
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfNebris2Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < PATCH_MIN || n > PATCH_MAX
        patch = n.coerceIn(PATCH_MIN, PATCH_MAX)
        rawPatch = n
        patchKnown = true

        // 破碎判定只在展幅 setter 回读；片数未配展幅时保留当前 ragged，避免空数据误报。
        recomputeDrape()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfNebris2Mark.CLAMPED
            }
            ragged -> {
                degraded = true
                stats = stats.copy(raggedCount = stats.raggedCount + 1)
                lastMark = ShelfNebris2Mark.RAGGED
            }
            else -> lastMark = ShelfNebris2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSpan(n: Int): Nebris2State {
        if (stage == ShelfNebris2Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设片数时展幅上报被拒，快照保持 Empty（展幅先于片数判 rejected）。
        if (!patchKnown) {
            return reject()
        }

        val idempotent = rawPatch != null && rawSpan != null && rawSpan == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfNebris2Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < SPAN_MIN || n > SPAN_MAX
        span = n.coerceIn(SPAN_MIN, SPAN_MAX)
        rawSpan = n
        spanKnown = true

        recomputeDrape()
        ragged = span < RAGGED_BELOW
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfNebris2Mark.CLAMPED
            }
            ragged -> {
                degraded = true
                stats = stats.copy(raggedCount = stats.raggedCount + 1)
                lastMark = ShelfNebris2Mark.RAGGED
            }
            else -> lastMark = ShelfNebris2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：垂坠感 = min(1, 皮片数/15×0.6 + 展幅/900×0.4)，再钳到 [0, 1]。 */
    private fun recomputeDrape() {
        val patchPart = patch.toFloat() / PATCH_BASE * PATCH_WEIGHT
        val spanPart = span.toFloat() / SPAN_BASE * SPAN_WEIGHT
        val rawDrape = patchPart + spanPart
        drape = minOf(DRAPE_MAX, rawDrape.coerceIn(DRAPE_MIN, DRAPE_MAX))
    }

    private fun onReset(): Nebris2State {
        patch = PATCH_MIN
        span = SPAN_MIN
        patchKnown = false
        spanKnown = false
        ragged = false
        drape = 0f
        rawPatch = null
        rawSpan = null
        degraded = false
        stage = ShelfNebris2Stage.Empty
        reason = null
        lastMark = ShelfNebris2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfNebris2Stage.Failed) {
            return
        }
        stage = when {
            !patchKnown -> ShelfNebris2Stage.Empty
            degraded -> ShelfNebris2Stage.Degraded
            else -> ShelfNebris2Stage.Ready
        }
    }

    private fun reject(): Nebris2State {
        lastMark = ShelfNebris2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 本包入参均为 Int，无非有限浮点入口；该分支为契约对齐保留，运行期不可达。
        reason = reasonText
        stage = ShelfNebris2Stage.Failed
        lastMark = ShelfNebris2Mark.INVALID
    }

    private fun publish(): Nebris2State {
        state = Nebris2State(
            spec = Nebris2Spec(patch = patch, spanMm = span),
            drape = drape,
            ragged = ragged,
        )
        return state
    }
}
