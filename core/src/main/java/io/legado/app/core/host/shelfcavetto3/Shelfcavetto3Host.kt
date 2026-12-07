package io.legado.app.core.host.shelfcavetto3

import io.legado.app.core.host.shelfcavetto3.Cavetto3Spec
import io.legado.app.core.host.shelfcavetto3.Cavetto3State
import io.legado.app.core.host.shelfcavetto3.Shelfcavetto3Event
import io.legado.app.core.host.shelfcavetto3.Shelfcavetto3Mark
import io.legado.app.core.host.shelfcavetto3.Shelfcavetto3Stage
import io.legado.app.core.host.shelfcavetto3.Shelfcavetto3Stats

/**
 * 凹圆线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，凹深 / 厚度钳制与
 * 薄刃判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① hollowMm 钳到 [10, 90]，越界计 clamped。
 * - ② thicknessMm 钳到 [5, 45]，越界计 clamped。
 * - ③ contour = min(1, 凹深/90×0.6 + 厚度/45×0.4)，再钳到 [0,1]。
 * - ④ thicknessMm < 12 时 knifeEdge=true，计 knifeEdge（12 不判）。
 * - ⑤ 同凹深同厚度重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / knifeEdge）/ Empty（未设凹深）/ Failed。
 */
class Shelfcavetto3Host {

    private companion object {
        /** 凹深下限（判据①）。 */
        const val HOLLOW_MIN = 10

        /** 凹深上限（判据①）。 */
        const val HOLLOW_MAX = 90

        /** 凹深归一基准：90mm 时凹深项为 1（判据③）。 */
        const val HOLLOW_BASE = 90f

        /** 凹深项权重（判据③）。 */
        const val HOLLOW_WEIGHT = 0.6f

        /** 厚度下限（判据②）。 */
        const val THICK_MIN = 5

        /** 厚度上限（判据②）。 */
        const val THICK_MAX = 45

        /** 厚度归一基准：45mm 时厚度项为 1（判据③）。 */
        const val THICK_BASE = 45f

        /** 厚度项权重（判据③）。 */
        const val THICK_WEIGHT = 0.4f

        /** 薄刃闸门：厚度严格小于此值判 knifeEdge（判据④）。 */
        const val KNIFE_EDGE_BELOW = 12

        /** 轮廓感下限（判据③）。 */
        const val CONTOUR_MIN = 0f

        /** 轮廓感上限（判据③）。 */
        const val CONTOUR_MAX = 1f
    }

    /** 当前线脚快照（不可变，外部只读）；未设凹深时规格为下限零值。 */
    var state: Cavetto3State = Cavetto3State(
        spec = Cavetto3Spec(hollowMm = HOLLOW_MIN, thicknessMm = THICK_MIN),
        contour = 0f,
        knifeEdge = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfcavetto3Stage = Shelfcavetto3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfcavetto3Mark = Shelfcavetto3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfcavetto3Stats = Shelfcavetto3Stats.Empty
        private set

    /** 当前凹深（已钳制）。 */
    private var hollow: Int = HOLLOW_MIN

    /** 当前厚度（已钳制）。 */
    private var thickness: Int = THICK_MIN

    /** 是否已设凹深（判据⑥ Empty 口径）。 */
    private var hollowKnown: Boolean = false

    /** 是否已设厚度；未设前不触发薄刃回读，避免空数据误报。 */
    private var thicknessKnown: Boolean = false

    /** 当前薄刃标记（快照回读）。 */
    private var knifeEdge: Boolean = false

    /** 当前轮廓感（快照回读）。 */
    private var contour: Float = 0f

    /** 上一条原始凹深；用于判据⑤幂等比对。 */
    private var rawHollow: Int? = null

    /** 上一条原始厚度；用于判据⑤幂等比对。 */
    private var rawThickness: Int? = null

    /** 降级置位：发生过 clamped / knifeEdge 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfcavetto3Event): Cavetto3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfcavetto3Event.SetHollow -> onSetHollow(event.mm)
            is Shelfcavetto3Event.SetThickness -> onSetThickness(event.mm)
            Shelfcavetto3Event.Reset -> onReset()
        }
    }

    private fun onSetHollow(n: Int): Cavetto3State {
        if (stage == Shelfcavetto3Stage.Failed) {
            return reject()
        }

        // 判据⑤：两值均已设且凹深未变才幂等，早退不改状态，避免重复累加钳制 / 薄刃计数。
        val idempotent = rawHollow != null && rawHollow == n && thicknessKnown
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfcavetto3Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < HOLLOW_MIN || n > HOLLOW_MAX
        hollow = n.coerceIn(HOLLOW_MIN, HOLLOW_MAX)
        rawHollow = n
        hollowKnown = true

        recomputeContour()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Shelfcavetto3Mark.CLAMPED
            }
            knifeEdge -> {
                degraded = true
                stats = stats.copy(knifeEdgeCount = stats.knifeEdgeCount + 1)
                lastMark = Shelfcavetto3Mark.KNIFE_EDGE
            }
            else -> lastMark = Shelfcavetto3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetThickness(n: Int): Cavetto3State {
        if (stage == Shelfcavetto3Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设凹深时厚度上报被拒，快照保持 Empty（厚度先于凹深判 rejected）。
        if (!hollowKnown) {
            return reject()
        }

        val idempotent = rawHollow != null && rawThickness != null && rawThickness == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfcavetto3Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < THICK_MIN || n > THICK_MAX
        thickness = n.coerceIn(THICK_MIN, THICK_MAX)
        rawThickness = n
        thicknessKnown = true

        recomputeContour()
        knifeEdge = thickness < KNIFE_EDGE_BELOW
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Shelfcavetto3Mark.CLAMPED
            }
            knifeEdge -> {
                degraded = true
                stats = stats.copy(knifeEdgeCount = stats.knifeEdgeCount + 1)
                lastMark = Shelfcavetto3Mark.KNIFE_EDGE
            }
            else -> lastMark = Shelfcavetto3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：轮廓感 = min(1, 凹深/90×0.6 + 厚度/45×0.4)，再钳到 [0, 1]。 */
    private fun recomputeContour() {
        val hollowPart = hollow.toFloat() / HOLLOW_BASE * HOLLOW_WEIGHT
        val thickPart = thickness.toFloat() / THICK_BASE * THICK_WEIGHT
        val rawContour = hollowPart + thickPart
        contour = minOf(CONTOUR_MAX, rawContour.coerceIn(CONTOUR_MIN, CONTOUR_MAX))
    }

    private fun onReset(): Cavetto3State {
        hollow = HOLLOW_MIN
        thickness = THICK_MIN
        hollowKnown = false
        thicknessKnown = false
        knifeEdge = false
        contour = 0f
        rawHollow = null
        rawThickness = null
        degraded = false
        stage = Shelfcavetto3Stage.Empty
        reason = null
        lastMark = Shelfcavetto3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Shelfcavetto3Stage.Failed) {
            return
        }
        stage = when {
            !hollowKnown -> Shelfcavetto3Stage.Empty
            degraded -> Shelfcavetto3Stage.Degraded
            else -> Shelfcavetto3Stage.Ready
        }
    }

    private fun reject(): Cavetto3State {
        lastMark = Shelfcavetto3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 本包入参均为 Int，无非有限浮点入口；该分支为契约对齐保留，运行期不可达。
        reason = reasonText
        stage = Shelfcavetto3Stage.Failed
        lastMark = Shelfcavetto3Mark.INVALID
    }

    private fun publish(): Cavetto3State {
        state = Cavetto3State(
            spec = Cavetto3Spec(hollowMm = hollow, thicknessMm = thickness),
            contour = contour,
            knifeEdge = knifeEdge,
        )
        return state
    }
}
