package io.legado.app.core.host.readingtabularium3

import io.legado.app.core.host.readingtabularium3.Readingtabularium3Event
import io.legado.app.core.host.readingtabularium3.Readingtabularium3Mark
import io.legado.app.core.host.readingtabularium3.Readingtabularium3Stage
import io.legado.app.core.host.readingtabularium3.Readingtabularium3Stats
import io.legado.app.core.host.readingtabularium3.Tabularium3Spec
import io.legado.app.core.host.readingtabularium3.Tabularium3State

/**
 * 档案库（tabularium）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，柜数 / 过道钳制与秩序折算、壅塞判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① cabinets 钳到 [2, 16]，越界计 clamped。
 * - ② aisleMm 钳到 [600, 2400]，越界计 clamped。
 * - ③ order = min(1, 柜数/16×0.5 + 过道/2400×0.5)，钳到 [0,1]。
 * - ④ aisleMm < 900mm 时 blocked=true，计 blocked（900 不判）。
 * - ⑤ 归一后同一规格重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / blocked）/ Empty（未设柜数）/ Failed；未设柜数时过道动作被拒。
 */
class ReadingTabularium3Host {

    private companion object {
        /** 柜数下限（判据①）。 */
        const val CAB_MIN = 2

        /** 柜数上限（判据①）。 */
        const val CAB_MAX = 16

        /** 过道宽下限 mm（判据②）。 */
        const val AISLE_MIN = 600

        /** 过道宽上限 mm（判据②）。 */
        const val AISLE_MAX = 2400

        /** 壅塞闸门：过道宽严格小于此值判 blocked（判据④）。 */
        const val BLOCKED_BELOW = 900

        /** 柜数折合秩序感权重（判据③）。 */
        const val WEIGHT_CAB = 0.5f

        /** 过道折合秩序感权重（判据③）。 */
        const val WEIGHT_AISLE = 0.5f

        /** 柜数归一分母（判据③）。 */
        const val CAB_NORM = 16f

        /** 过道宽归一分母 mm（判据③）。 */
        const val AISLE_NORM = 2400f

        /** 秩序感归一上限（判据③）。 */
        const val ORDER_MAX = 1f
    }

    /** 当前档案库快照（不可变，外部只读）；未设柜数时规格为零值。 */
    var state: Tabularium3State = Tabularium3State(
        spec = Tabularium3Spec(cabinets = 0, aisleMm = 0),
        order = 0f,
        blocked = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingtabularium3Stage = Readingtabularium3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingtabularium3Mark = Readingtabularium3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingtabularium3Stats = Readingtabularium3Stats.Empty
        private set

    /** 当前归一后的柜数。 */
    private var cabinets: Int = 0

    /** 柜数是否已设置；未设置落 Empty（判据⑥）。 */
    private var cabinetsSet: Boolean = false

    /** 当前归一后的过道宽 mm。 */
    private var aisle: Int = 0

    /** 过道是否已设置；未设置前不触发秩序折算与壅塞判定（边界守卫）。 */
    private var aisleSet: Boolean = false

    /** 当前秩序感折算值。 */
    private var order: Float = 0f

    /** 当前是否壅塞。 */
    private var blocked: Boolean = false

    /** 降级置位：发生过 clamped / blocked 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 为什么事件收口在这一个分派：柜数/过道钳制、秩序折算与壅塞判定只此一处改内部规格，
     * 外部不就地改柜数过道，保证 Ready/Degraded/Empty/Failed 四态迁移与折算口径一致。
     */
    fun dispatch(event: Readingtabularium3Event): Tabularium3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingtabularium3Event.SetCabinets -> onSetCabinets(event.n)
            is Readingtabularium3Event.SetAisle -> onSetAisle(event.mm)
            Readingtabularium3Event.Reset -> onReset()
        }
    }

    private fun onSetCabinets(n: Int): Tabularium3State {
        if (stage == Readingtabularium3Stage.Failed) {
            return reject()
        }
        val clamped = n < CAB_MIN || n > CAB_MAX
        val cabClamped = n.coerceIn(CAB_MIN, CAB_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (cabinetsSet && cabinets == cabClamped && aisle == this.aisle) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingtabularium3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        cabinets = cabClamped
        cabinetsSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (blocked) {
            degraded = true
            stats = stats.copy(blockedCount = stats.blockedCount + 1)
        }
        lastMark = when {
            blocked -> Readingtabularium3Mark.BLOCKED
            clamped -> Readingtabularium3Mark.CLAMPED
            else -> Readingtabularium3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAisle(mm: Int): Tabularium3State {
        if (stage == Readingtabularium3Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设柜数时过道动作被拒，快照保持空态。
        if (!cabinetsSet) {
            return reject()
        }
        val clamped = mm < AISLE_MIN || mm > AISLE_MAX
        val aisleClamped = mm.coerceIn(AISLE_MIN, AISLE_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (aisleSet && aisle == aisleClamped && cabinets == this.cabinets) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingtabularium3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        aisle = aisleClamped
        aisleSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (blocked) {
            degraded = true
            stats = stats.copy(blockedCount = stats.blockedCount + 1)
        }
        lastMark = when {
            blocked -> Readingtabularium3Mark.BLOCKED
            clamped -> Readingtabularium3Mark.CLAMPED
            else -> Readingtabularium3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 秩序感 = min(1, 柜数/16×0.5 + 过道/2400×0.5)；壅塞 = 过道 < 900（判据③④）。 */
    private fun recompute() {
        if (!cabinetsSet) {
            order = 0f
            blocked = false
            return
        }
        // W586 教训：第二字段未设前不回读壅塞判定，避免拿默认值误判。
        if (!aisleSet) {
            order = 0f
            blocked = false
            return
        }
        val cabPart = cabinets.toFloat() / CAB_NORM * WEIGHT_CAB
        val aislePart = aisle.toFloat() / AISLE_NORM * WEIGHT_AISLE
        val raw = cabPart + aislePart
        order = minOf(ORDER_MAX, raw).coerceIn(0f, ORDER_MAX)
        blocked = aisle < BLOCKED_BELOW
    }

    private fun onReset(): Tabularium3State {
        cabinets = 0
        cabinetsSet = false
        aisle = 0
        aisleSet = false
        order = 0f
        blocked = false
        degraded = false
        stage = Readingtabularium3Stage.Empty
        reason = null
        lastMark = Readingtabularium3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Readingtabularium3Stage.Failed) {
            return
        }
        stage = when {
            !cabinetsSet -> Readingtabularium3Stage.Empty
            degraded -> Readingtabularium3Stage.Degraded
            else -> Readingtabularium3Stage.Ready
        }
    }

    private fun reject(): Tabularium3State {
        lastMark = Readingtabularium3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): Tabularium3State {
        state = Tabularium3State(
            spec = Tabularium3Spec(cabinets = cabinets, aisleMm = aisle),
            order = order,
            blocked = blocked,
        )
        return state
    }
}
