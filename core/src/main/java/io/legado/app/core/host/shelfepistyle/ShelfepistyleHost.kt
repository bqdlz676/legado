package io.legado.app.core.host.shelfepistyle

import kotlin.math.min

/**
 * 柱顶楣状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱数 / 柱径 / 楣高钳制、
 * 承重比折算与超载判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① columns 钳到 [2, 20]，越界计 clamped。
 * - ② columnDiaMm 钳到 [200, 1500]，越界计 clamped。
 * - ③ architraveMm 钳到 [150, 1200]，越界计 clamped。
 * - ④ capacity = 柱数 × 柱径 × 1.2；loadRatio = min(2, 楣高 × 柱数 / capacity)，再钳到 [0, 2]。
 * - ⑤ loadRatio > 1.4f 时 overloaded=true，计 overloaded。
 * - ⑥ 同柱数同柱径同楣高幂等，计 idempotent。
 * - ⑦ Ready / Degraded（clamped / overloaded）/ Empty（未设柱）/ Failed。
 *
 * 备注：本包三个字段恒为 Int，不存在 NaN / 无穷大入口；`fail()` / `INVALID` / `Failed`
 * 为对齐三包四态契约的预留收口，当前公共事件不可达，后续若接入浮点事件须先补有限值校验。
 */
class ShelfepistyleHost {

    private companion object {

        /** 柱数下限（判据①）。 */
        const val COL_MIN = 2

        /** 柱数上限（判据①）。 */
        const val COL_MAX = 20

        /** 柱径下限（毫米，判据②）。 */
        const val DIA_MIN = 200

        /** 柱径上限（毫米，判据②）。 */
        const val DIA_MAX = 1500

        /** 楣高下限（毫米，判据③）。 */
        const val ARCH_MIN = 150

        /** 楣高上限（毫米，判据③）。 */
        const val ARCH_MAX = 1200

        /** 柱体承载折算系数：capacity = 柱数 × 柱径 × 系数（判据④）。 */
        const val CAPACITY_FACTOR = 1.2f

        /** 承重比下限（判据④）。 */
        const val RATIO_MIN = 0f

        /** 承重比上限（判据④）。 */
        const val RATIO_MAX = 2f

        /** 超载闸门：承重比严格大于 1.4 才计入超载（判据⑤）。 */
        const val OVERLOAD_GATE = 1.4f
    }

    /** 当前楣部快照（不可变，外部只读）。 */
    var state: EpistyleState = EpistyleState(
        spec = EpistyleSpec(columns = COL_MIN, columnDiaMm = DIA_MIN, architraveMm = ARCH_MIN),
        loadRatio = 0f,
        overloaded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfepistyleStage = ShelfepistyleStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfepistyleMark = ShelfepistyleMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfepistyleStats = ShelfepistyleStats.Empty
        private set

    /** 当前柱数（已钳制）。 */
    private var columns: Int = COL_MIN

    /** 当前柱径（已钳制）。 */
    private var diameter: Int = DIA_MIN

    /** 当前楣高（已钳制）。 */
    private var architrave: Int = ARCH_MIN

    /** 是否已设柱数（判据⑦ Empty 口径）。 */
    private var columnsKnown: Boolean = false

    /** 是否已设柱径（楣高事件的前置口径）。 */
    private var diameterKnown: Boolean = false

    /** 当前超载标记（快照回读）。 */
    private var overloaded: Boolean = false

    /** 当前承重比（快照回读）。 */
    private var loadRatio: Float = 0f

    /** 上一条原始柱数；用于判据⑥幂等比对。 */
    private var rawColumns: Int? = null

    /** 上一条原始柱径；用于判据⑥幂等比对。 */
    private var rawDiameter: Int? = null

    /** 上一条原始楣高；用于判据⑥幂等比对。 */
    private var rawArchitrave: Int? = null

    /** 降级置位：发生过 clamped / overloaded 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfepistyleEvent): EpistyleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfepistyleEvent.SetColumns -> onSetColumns(event.n)
            is ShelfepistyleEvent.SetDiameter -> onSetDiameter(event.mm)
            is ShelfepistyleEvent.SetArchitrave -> onSetArchitrave(event.mm)
            ShelfepistyleEvent.Reset -> onReset()
        }
    }

    private fun onSetColumns(n: Int): EpistyleState {
        if (stage == ShelfepistyleStage.Failed) {
            return reject()
        }
        columnsKnown = true

        // 判据⑥：连续同柱数同柱径同楣高幂等，早退不改状态，避免重复累计超载 / 钳制计数。
        val idempotent = rawColumns != null && rawColumns == n && rawDiameter != null && rawArchitrave != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfepistyleMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < COL_MIN || n > COL_MAX
        columns = n.coerceIn(COL_MIN, COL_MAX)
        rawColumns = n

        recomputeRatio()
        // 超载由承重比闸门判定：柱数事件只回读快照标记，不重复累计超载计数，避免同态双计。
        overloaded = loadRatio > OVERLOAD_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfepistyleMark.CLAMPED
            }
            overloaded -> {
                degraded = true
                stats = stats.copy(overloadedCount = stats.overloadedCount + 1)
                lastMark = ShelfepistyleMark.OVERLOADED
            }
            else -> lastMark = ShelfepistyleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDiameter(mm: Int): EpistyleState {
        if (stage == ShelfepistyleStage.Failed) {
            return reject()
        }
        // 判据⑦：未设柱数时柱径上报被拒，快照保持 Empty。
        if (!columnsKnown) {
            stage = ShelfepistyleStage.Empty
            return reject()
        }

        // 判据⑥：连续同柱径同柱数同楣高幂等，早退不改状态。
        val idempotent = rawColumns != null && rawDiameter != null && rawDiameter == mm && rawArchitrave != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfepistyleMark.IDEMPOTENT
            return publish()
        }

        val clamped = mm < DIA_MIN || mm > DIA_MAX
        diameter = mm.coerceIn(DIA_MIN, DIA_MAX)
        diameterKnown = true
        rawDiameter = mm

        recomputeRatio()
        overloaded = loadRatio > OVERLOAD_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfepistyleMark.CLAMPED
            }
            overloaded -> {
                degraded = true
                stats = stats.copy(overloadedCount = stats.overloadedCount + 1)
                lastMark = ShelfepistyleMark.OVERLOADED
            }
            else -> lastMark = ShelfepistyleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetArchitrave(mm: Int): EpistyleState {
        if (stage == ShelfepistyleStage.Failed) {
            return reject()
        }
        // 判据⑦：未设柱径前楣高上报被拒，快照保持 Empty。
        if (!columnsKnown || !diameterKnown) {
            stage = ShelfepistyleStage.Empty
            return reject()
        }

        // 判据⑥：连续同楣高同柱数同柱径幂等，早退不改状态。
        val idempotent = rawColumns != null && rawDiameter != null && rawArchitrave != null && rawArchitrave == mm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfepistyleMark.IDEMPOTENT
            return publish()
        }

        val clamped = mm < ARCH_MIN || mm > ARCH_MAX
        architrave = mm.coerceIn(ARCH_MIN, ARCH_MAX)
        rawArchitrave = mm

        recomputeRatio()
        overloaded = loadRatio > OVERLOAD_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfepistyleMark.CLAMPED
            }
            overloaded -> {
                degraded = true
                stats = stats.copy(overloadedCount = stats.overloadedCount + 1)
                lastMark = ShelfepistyleMark.OVERLOADED
            }
            else -> lastMark = ShelfepistyleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据④：capacity = 柱数 × 柱径 × 1.2；loadRatio = min(2, 楣高 × 柱数 / capacity)，再钳到 [0, 2]。 */
    private fun recomputeRatio() {
        val capacity = columns.toFloat() * diameter.toFloat() * CAPACITY_FACTOR
        val rawRatio = architrave.toFloat() * columns.toFloat() / capacity
        loadRatio = min(RATIO_MAX, rawRatio.coerceIn(RATIO_MIN, RATIO_MAX))
    }

    private fun onReset(): EpistyleState {
        columns = COL_MIN
        diameter = DIA_MIN
        architrave = ARCH_MIN
        columnsKnown = false
        diameterKnown = false
        overloaded = false
        loadRatio = 0f
        rawColumns = null
        rawDiameter = null
        rawArchitrave = null
        degraded = false
        stage = ShelfepistyleStage.Empty
        reason = null
        lastMark = ShelfepistyleMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfepistyleStage.Failed) {
            return
        }
        stage = when {
            !columnsKnown -> ShelfepistyleStage.Empty
            degraded -> ShelfepistyleStage.Degraded
            else -> ShelfepistyleStage.Ready
        }
    }

    private fun reject(): EpistyleState {
        lastMark = ShelfepistyleMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：Int 字段恒有限，当前无公共路径触发；激活前须先补有限值校验。
        reason = reasonText
        stage = ShelfepistyleStage.Failed
        lastMark = ShelfepistyleMark.INVALID
    }

    private fun publish(): EpistyleState {
        state = EpistyleState(
            spec = EpistyleSpec(columns = columns, columnDiaMm = diameter, architraveMm = architrave),
            loadRatio = loadRatio,
            overloaded = overloaded,
        )
        return state
    }
}
