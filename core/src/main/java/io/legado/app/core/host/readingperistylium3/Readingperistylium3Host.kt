package io.legado.app.core.host.readingperistylium3

import io.legado.app.core.host.readingperistylium3.Peristylium3Spec
import io.legado.app.core.host.readingperistylium3.Peristylium3State
import io.legado.app.core.host.readingperistylium3.Readingperistylium3Event
import io.legado.app.core.host.readingperistylium3.Readingperistylium3Mark
import io.legado.app.core.host.readingperistylium3.Readingperistylium3Stage
import io.legado.app.core.host.readingperistylium3.Readingperistylium3Stats

/**
 * 列柱回廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱数 / 回廊宽钳制与
 * 局促判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① columns 钳到 [4, 28]，越界计 clamped。
 * - ② walkMm 钳到 [900, 3000]，越界计 clamped。
 * - ③ bound = min(1, 柱数/28×0.45 + 回廊宽/3000×0.55)，再钳到 [0,1]。
 * - ④ walkMm < 1200 时 cramped=true，计 cramped（1200 不判）。
 * - ⑤ 同柱数同回廊宽重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / cramped）/ Empty（未设柱数）/ Failed。
 */
class Readingperistylium3Host {

    private companion object {
        /** 柱数下限（判据①）。 */
        const val COL_MIN = 4

        /** 柱数上限（判据①）。 */
        const val COL_MAX = 28

        /** 柱数归一基准：28 柱时柱数项为 1（判据③）。 */
        const val COL_BASE = 28f

        /** 柱数项权重（判据③）。 */
        const val COL_WEIGHT = 0.45f

        /** 回廊宽下限（判据②）。 */
        const val WALK_MIN = 900

        /** 回廊宽上限（判据②）。 */
        const val WALK_MAX = 3000

        /** 回廊宽归一基准：3000mm 时回廊项为 1（判据③）。 */
        const val WALK_BASE = 3000f

        /** 回廊宽项权重（判据③）。 */
        const val WALK_WEIGHT = 0.55f

        /** 局促闸门：回廊宽严格小于此值判 cramped（判据④）。 */
        const val CRAMPED_BELOW = 1200

        /** 围合度下限（判据③）。 */
        const val BOUND_MIN = 0f

        /** 围合度上限（判据③）。 */
        const val BOUND_MAX = 1f
    }

    /** 当前回廊快照（不可变，外部只读）；未设柱数时规格为下限零值。 */
    var state: Peristylium3State = Peristylium3State(
        spec = Peristylium3Spec(columns = COL_MIN, walkMm = WALK_MIN),
        bound = 0f,
        cramped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingperistylium3Stage = Readingperistylium3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingperistylium3Mark = Readingperistylium3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingperistylium3Stats = Readingperistylium3Stats.Empty
        private set

    /** 当前柱数（已钳制）。 */
    private var columns: Int = COL_MIN

    /** 当前回廊宽（已钳制）。 */
    private var walk: Int = WALK_MIN

    /** 是否已设柱数（判据⑥ Empty 口径）。 */
    private var columnsKnown: Boolean = false

    /** 是否已设回廊宽；未设前不触发局促回读，避免空数据误报。 */
    private var walkKnown: Boolean = false

    /** 当前局促标记（快照回读）。 */
    private var cramped: Boolean = false

    /** 当前围合度（快照回读）。 */
    private var bound: Float = 0f

    /** 上一条原始柱数；用于判据⑤幂等比对。 */
    private var rawColumns: Int? = null

    /** 上一条原始回廊宽；用于判据⑤幂等比对。 */
    private var rawWalk: Int? = null

    /** 降级置位：发生过 clamped / cramped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingperistylium3Event): Peristylium3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingperistylium3Event.SetColumns -> onSetColumns(event.n)
            is Readingperistylium3Event.SetWalk -> onSetWalk(event.mm)
            Readingperistylium3Event.Reset -> onReset()
        }
    }

    private fun onSetColumns(n: Int): Peristylium3State {
        if (stage == Readingperistylium3Stage.Failed) {
            return reject()
        }

        // 判据⑤：两值均已设且柱数未变才幂等，早退不改状态，避免重复累加钳制 / 局促计数。
        val idempotent = rawColumns != null && rawColumns == n && walkKnown
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingperistylium3Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < COL_MIN || n > COL_MAX
        columns = n.coerceIn(COL_MIN, COL_MAX)
        rawColumns = n
        columnsKnown = true

        recomputeBound()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Readingperistylium3Mark.CLAMPED
            }
            cramped -> {
                degraded = true
                stats = stats.copy(crampedCount = stats.crampedCount + 1)
                lastMark = Readingperistylium3Mark.CRAMPED
            }
            else -> lastMark = Readingperistylium3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWalk(n: Int): Peristylium3State {
        if (stage == Readingperistylium3Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设柱数时回廊宽上报被拒，快照保持 Empty（回廊宽先于柱数判 rejected）。
        if (!columnsKnown) {
            return reject()
        }

        val idempotent = rawColumns != null && rawWalk != null && rawWalk == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingperistylium3Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < WALK_MIN || n > WALK_MAX
        walk = n.coerceIn(WALK_MIN, WALK_MAX)
        rawWalk = n
        walkKnown = true

        recomputeBound()
        cramped = walk < CRAMPED_BELOW
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Readingperistylium3Mark.CLAMPED
            }
            cramped -> {
                degraded = true
                stats = stats.copy(crampedCount = stats.crampedCount + 1)
                lastMark = Readingperistylium3Mark.CRAMPED
            }
            else -> lastMark = Readingperistylium3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：围合度 = min(1, 柱数/28×0.45 + 回廊宽/3000×0.55)，再钳到 [0, 1]。 */
    private fun recomputeBound() {
        val colPart = columns.toFloat() / COL_BASE * COL_WEIGHT
        val walkPart = walk.toFloat() / WALK_BASE * WALK_WEIGHT
        val rawBound = colPart + walkPart
        bound = minOf(BOUND_MAX, rawBound.coerceIn(BOUND_MIN, BOUND_MAX))
    }

    private fun onReset(): Peristylium3State {
        columns = COL_MIN
        walk = WALK_MIN
        columnsKnown = false
        walkKnown = false
        cramped = false
        bound = 0f
        rawColumns = null
        rawWalk = null
        degraded = false
        stage = Readingperistylium3Stage.Empty
        reason = null
        lastMark = Readingperistylium3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Readingperistylium3Stage.Failed) {
            return
        }
        stage = when {
            !columnsKnown -> Readingperistylium3Stage.Empty
            degraded -> Readingperistylium3Stage.Degraded
            else -> Readingperistylium3Stage.Ready
        }
    }

    private fun reject(): Peristylium3State {
        lastMark = Readingperistylium3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 本包入参均为 Int，无非有限浮点入口；该分支为契约对齐保留，运行期不可达。
        reason = reasonText
        stage = Readingperistylium3Stage.Failed
        lastMark = Readingperistylium3Mark.INVALID
    }

    private fun publish(): Peristylium3State {
        state = Peristylium3State(
            spec = Peristylium3Spec(columns = columns, walkMm = walk),
            bound = bound,
            cramped = cramped,
        )
        return state
    }
}
