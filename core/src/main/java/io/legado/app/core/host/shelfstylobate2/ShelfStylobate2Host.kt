package io.legado.app.core.host.shelfstylobate2

import io.legado.app.core.host.shelfstylobate2.Shelfstylobate2Event
import io.legado.app.core.host.shelfstylobate2.Shelfstylobate2Mark
import io.legado.app.core.host.shelfstylobate2.Shelfstylobate2Stage
import io.legado.app.core.host.shelfstylobate2.ShelfStylobate2Stats
import io.legado.app.core.host.shelfstylobate2.Stylobate2Spec
import io.legado.app.core.host.shelfstylobate2.Stylobate2State

/**
 * 柱础台状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱数 / 基座宽钳制与
 * 浅埋判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① columns 钳到 [2, 12]，越界计 clamped。
 * - ② baseMm 钳到 [200, 1100]，越界计 clamped；未设柱数时 SetBase 拒入。
 * - ③ footing = 柱数/12×0.4 + 基座宽/1100×0.6，取 min(1) 后钳到 [0,1]。
 * - ④ baseMm < 300 时 shallow=true，计 shallow（300 不判）。
 * - ⑤ 同柱数 / 同基座宽重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / shallow）/ Empty（未设柱数）/ Failed。
 */
class ShelfStylobate2Host {

    private companion object {
        /** 柱数下限（判据①）。 */
        const val COL_MIN = 2

        /** 柱数上限（判据①）。 */
        const val COL_MAX = 12

        /** 基座宽下限毫米（判据②）。 */
        const val BASE_MIN = 200

        /** 基座宽上限毫米（判据②）。 */
        const val BASE_MAX = 1100

        /** 浅埋阈值：基座宽严格小于此值判 shallow（判据④）。 */
        const val SHALLOW_BELOW = 300

        /** 柱数折合承压感权重（判据③）。 */
        const val WEIGHT_COL = 0.4f

        /** 基座宽折合承压感权重（判据③）。 */
        const val WEIGHT_BASE = 0.6f
    }

    /** 当前柱础台快照（不可变，外部只读）；未设柱数时规格为零值。 */
    var state: Stylobate2State = Stylobate2State(
        spec = Stylobate2Spec(columns = 0, baseMm = 0),
        footing = 0f,
        shallow = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfstylobate2Stage = Shelfstylobate2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfstylobate2Mark = Shelfstylobate2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfStylobate2Stats = ShelfStylobate2Stats.Empty
        private set

    /** 当前柱数；null 表示未设柱数（Empty）。 */
    private var columns: Int? = null

    /** 当前基座宽毫米（判据②）。 */
    private var baseMm: Int = 0

    /** 是否已设过柱数；未设落 Empty（判据⑥）。 */
    private var columnsSet: Boolean = false

    /** 基座宽是否已设过；浅埋守卫，避免首字段刚设、次字段仍默认时误判（二阶教训 W586）。 */
    private var baseSet: Boolean = false

    /** 降级置位：发生过 clamped / shallow 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfstylobate2Event): Stylobate2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfstylobate2Event.SetColumns -> onSetColumns(event.n)
            is Shelfstylobate2Event.SetBase -> onSetBase(event.mm)
            is Shelfstylobate2Event.Reset -> onReset()
        }
    }

    private fun onSetColumns(raw: Int): Stylobate2State {
        if (stage == Shelfstylobate2Stage.Failed) {
            return reject()
        }
        val stored = columns
        if (columnsSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfstylobate2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < COL_MIN || raw > COL_MAX
        columns = raw.coerceIn(COL_MIN, COL_MAX)
        columnsSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Shelfstylobate2Mark.CLAMPED else Shelfstylobate2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBase(raw: Int): Stylobate2State {
        if (stage == Shelfstylobate2Stage.Failed) {
            return reject()
        }
        // 判据②：基座宽须后于柱数设置；未设柱数先下发基座宽，拒入不改状态。
        if (!columnsSet) {
            return reject()
        }
        if (baseSet && raw == baseMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfstylobate2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < BASE_MIN || raw > BASE_MAX
        baseMm = raw.coerceIn(BASE_MIN, BASE_MAX)
        baseSet = true
        val shallow = baseMm < SHALLOW_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (shallow) {
            degraded = true
            stats = stats.copy(shallowCount = stats.shallowCount + 1)
        }
        lastMark = when {
            shallow -> Shelfstylobate2Mark.SHALLOW
            clamped -> Shelfstylobate2Mark.CLAMPED
            else -> Shelfstylobate2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Stylobate2State {
        columns = null
        baseMm = 0
        columnsSet = false
        baseSet = false
        degraded = false
        reason = null
        stage = Shelfstylobate2Stage.Empty
        lastMark = Shelfstylobate2Mark.PLAIN
        return publish()
    }

    /** 承压感：柱数/12×0.4 + 基座宽/1100×0.6，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun footingOf(): Float {
        val colPart = (columns ?: 0).toFloat() / COL_MAX * WEIGHT_COL
        val basePart = baseMm.toFloat() / BASE_MAX * WEIGHT_BASE
        val raw = minOf(1f, colPart + basePart)
        return raw.coerceIn(0f, 1f)
    }

    /** 浅埋：基座宽严格小于 300，且基座宽确已设置（判据④）。 */
    private fun shallowOf(): Boolean = baseSet && baseMm < SHALLOW_BELOW

    private fun refreshStage() {
        if (stage == Shelfstylobate2Stage.Failed) {
            return
        }
        stage = when {
            !columnsSet -> Shelfstylobate2Stage.Empty
            degraded -> Shelfstylobate2Stage.Degraded
            else -> Shelfstylobate2Stage.Ready
        }
    }

    private fun reject(): Stylobate2State {
        lastMark = Shelfstylobate2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Shelfstylobate2Stage.Failed
        lastMark = Shelfstylobate2Mark.INVALID
    }

    private fun publish(): Stylobate2State {
        val spec = Stylobate2Spec(columns = columns ?: 0, baseMm = baseMm)
        state = Stylobate2State(spec = spec, footing = footingOf(), shallow = shallowOf())
        return state
    }
}
