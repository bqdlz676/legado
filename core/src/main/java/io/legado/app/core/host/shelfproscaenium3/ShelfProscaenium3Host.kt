package io.legado.app.core.host.shelfproscaenium3

import io.legado.app.core.host.shelfproscaenium3.Proscaenium3Spec
import io.legado.app.core.host.shelfproscaenium3.Proscaenium3State
import io.legado.app.core.host.shelfproscaenium3.Shelfproscaenium3Event
import io.legado.app.core.host.shelfproscaenium3.Shelfproscaenium3Mark
import io.legado.app.core.host.shelfproscaenium3.Shelfproscaenium3Stage
import io.legado.app.core.host.shelfproscaenium3.Shelfproscaenium3Stats

/**
 * 台口（proscaenium）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，柱数 / 台深钳制与台前宽感折算、逼仄判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① columns 钳到 [3, 15]，越界计 clamped。
 * - ② stageMm 钳到 [1500, 6000]，越界计 clamped。
 * - ③ frontage = 柱数/15×0.45 + 台深/6000×0.55，取 min(1) 后钳到 [0,1]。
 * - ④ stageMm < 2200mm 时 narrow=true，计 narrow（2200 不判）。
 * - ⑤ 归一后同一规格重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / narrow）/ Empty（未设柱数）/ Failed；未设柱数时台深动作被拒。
 *
 * 备注：本包两个字段恒为 Int，不存在 NaN / 无穷大入口；`fail()` / `INVALID` / `Failed`
 * 为对齐三包四态契约的预留收口，当前公共事件不可达，后续若接入浮点事件须先补有限值校验。
 */
class ShelfProscaenium3Host {

    private companion object {
        /** 柱数下限（判据①）。 */
        const val COL_MIN = 3

        /** 柱数上限（判据①）。 */
        const val COL_MAX = 15

        /** 台深下限（毫米，判据②）。 */
        const val STAGE_MIN = 1500

        /** 台深上限（毫米，判据②）。 */
        const val STAGE_MAX = 6000

        /** 逼仄闸门：台深严格小于此值判 narrow（判据④）。 */
        const val NARROW_BELOW = 2200

        /** 柱数折合宽感权重（判据③）。 */
        const val WEIGHT_COL = 0.45f

        /** 台深折合宽感权重（判据③）。 */
        const val WEIGHT_STAGE = 0.55f

        /** 柱数归一分母（判据③）。 */
        const val COL_NORM = 15f

        /** 台深归一分母（判据③）。 */
        const val STAGE_NORM = 6000f

        /** 宽感归一上限（判据③）。 */
        const val FRONTAGE_MAX = 1f
    }

    /** 当前台口快照（不可变，外部只读）；未设柱数时规格为区间下限哨兵。 */
    var state: Proscaenium3State = Proscaenium3State(
        spec = Proscaenium3Spec(columns = COL_MIN, stageMm = STAGE_MIN),
        frontage = 0f,
        narrow = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfproscaenium3Stage = Shelfproscaenium3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfproscaenium3Mark = Shelfproscaenium3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfproscaenium3Stats = Shelfproscaenium3Stats.Empty
        private set

    /** 当前归一后的柱数。 */
    private var columns: Int = COL_MIN

    /** 柱数是否已设置；未设置落 Empty（判据⑥）。 */
    private var columnsSet: Boolean = false

    /** 当前归一后的台深（毫米）。 */
    private var stageMm: Int = STAGE_MIN

    /** 台深是否已设置；未设置前不触发宽感折算与逼仄判定（边界守卫）。 */
    private var stageSet: Boolean = false

    /** 当前台前宽感折算值。 */
    private var frontage: Float = 0f

    /** 当前是否逼仄。 */
    private var narrow: Boolean = false

    /** 降级置位：发生过 clamped / narrow 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 为什么事件收口在这一个分派：柱数/台深钳制、台前宽感折算与逼仄判定只此一处改内部规格，
     * 外部不就地改柱数台深，保证 Ready/Degraded/Empty/Failed 四态迁移与折算口径一致。
     */
    fun dispatch(event: Shelfproscaenium3Event): Proscaenium3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfproscaenium3Event.SetColumns -> onSetColumns(event.n)
            is Shelfproscaenium3Event.SetStage -> onSetStage(event.mm)
            Shelfproscaenium3Event.Reset -> onReset()
        }
    }

    private fun onSetColumns(n: Int): Proscaenium3State {
        if (stage == Shelfproscaenium3Stage.Failed) {
            return reject()
        }
        val clamped = n < COL_MIN || n > COL_MAX
        val colClamped = n.coerceIn(COL_MIN, COL_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (columnsSet && columns == colClamped && stageMm == this.stageMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfproscaenium3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        columns = colClamped
        columnsSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (narrow) {
            degraded = true
            stats = stats.copy(narrowCount = stats.narrowCount + 1)
        }
        lastMark = when {
            narrow -> Shelfproscaenium3Mark.NARROW
            clamped -> Shelfproscaenium3Mark.CLAMPED
            else -> Shelfproscaenium3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetStage(mm: Int): Proscaenium3State {
        if (stage == Shelfproscaenium3Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设柱数时台深动作被拒，快照保持空态。
        if (!columnsSet) {
            return reject()
        }
        val clamped = mm < STAGE_MIN || mm > STAGE_MAX
        val stageClamped = mm.coerceIn(STAGE_MIN, STAGE_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (stageSet && stageMm == stageClamped && columns == this.columns) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfproscaenium3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        stageMm = stageClamped
        stageSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (narrow) {
            degraded = true
            stats = stats.copy(narrowCount = stats.narrowCount + 1)
        }
        lastMark = when {
            narrow -> Shelfproscaenium3Mark.NARROW
            clamped -> Shelfproscaenium3Mark.CLAMPED
            else -> Shelfproscaenium3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 宽感 = min(1, 柱数/15×0.45 + 台深/6000×0.55)；逼仄 = 台深 < 2200（判据③④）。 */
    private fun recompute() {
        if (!columnsSet) {
            frontage = 0f
            narrow = false
            return
        }
        // W586 教训：第二字段未设前不回读逼仄判定，避免拿默认值误判。
        if (!stageSet) {
            frontage = 0f
            narrow = false
            return
        }
        val colPart = columns.toFloat() / COL_NORM * WEIGHT_COL
        val stagePart = stageMm.toFloat() / STAGE_NORM * WEIGHT_STAGE
        val raw = colPart + stagePart
        frontage = minOf(FRONTAGE_MAX, raw).coerceIn(0f, FRONTAGE_MAX)
        narrow = stageMm < NARROW_BELOW
    }

    private fun onReset(): Proscaenium3State {
        columns = COL_MIN
        columnsSet = false
        stageMm = STAGE_MIN
        stageSet = false
        frontage = 0f
        narrow = false
        degraded = false
        stage = Shelfproscaenium3Stage.Empty
        reason = null
        lastMark = Shelfproscaenium3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Shelfproscaenium3Stage.Failed) {
            return
        }
        stage = when {
            !columnsSet -> Shelfproscaenium3Stage.Empty
            degraded -> Shelfproscaenium3Stage.Degraded
            else -> Shelfproscaenium3Stage.Ready
        }
    }

    private fun reject(): Proscaenium3State {
        lastMark = Shelfproscaenium3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：Int 字段恒有限，当前无公共路径触发；激活前须先补有限值校验。
        reason = reasonText
        stage = Shelfproscaenium3Stage.Failed
        lastMark = Shelfproscaenium3Mark.INVALID
    }

    private fun publish(): Proscaenium3State {
        state = Proscaenium3State(
            spec = Proscaenium3Spec(columns = columns, stageMm = stageMm),
            frontage = frontage,
            narrow = narrow,
        )
        return state
    }
}
