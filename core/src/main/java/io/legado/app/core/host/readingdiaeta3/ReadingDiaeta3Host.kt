package io.legado.app.core.host.readingdiaeta3

import io.legado.app.core.host.readingdiaeta3.Diaeta3Spec
import io.legado.app.core.host.readingdiaeta3.Diaeta3State
import io.legado.app.core.host.readingdiaeta3.Readingdiaeta3Event
import io.legado.app.core.host.readingdiaeta3.Readingdiaeta3Mark
import io.legado.app.core.host.readingdiaeta3.Readingdiaeta3Stage
import io.legado.app.core.host.readingdiaeta3.Readingdiaeta3Stats

/**
 * 起居套间（diaeta）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，房数 / 庭院宽钳制与幽居感折算、局促判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① rooms 钳到 [2, 10]，越界计 clamped。
 * - ② courtMm 钳到 [2000, 9000]，越界计 clamped。
 * - ③ retreat = 房数/10×0.4 + 庭院宽/9000×0.6，取 min(1) 后钳到 [0,1]。
 * - ④ courtMm < 3000mm 时 cramped=true，计 cramped（3000 不判）。
 * - ⑤ 归一后同一规格重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / cramped）/ Empty（未设房数）/ Failed；未设房数时庭院宽动作被拒。
 *
 * 备注：本包两个字段恒为 Int，不存在 NaN / 无穷大入口；`fail()` / `INVALID` / `Failed`
 * 为对齐三包四态契约的预留收口，当前公共事件不可达，后续若接入浮点事件须先补有限值校验。
 */
class ReadingDiaeta3Host {

    private companion object {
        /** 房数下限（判据①）。 */
        const val ROOM_MIN = 2

        /** 房数上限（判据①）。 */
        const val ROOM_MAX = 10

        /** 庭院宽下限（毫米，判据②）。 */
        const val COURT_MIN = 2000

        /** 庭院宽上限（毫米，判据②）。 */
        const val COURT_MAX = 9000

        /** 局促闸门：庭院宽严格小于此值判 cramped（判据④）。 */
        const val CRAMPED_BELOW = 3000

        /** 房数折合幽居感权重（判据③）。 */
        const val WEIGHT_ROOM = 0.4f

        /** 庭院宽折合幽居感权重（判据③）。 */
        const val WEIGHT_COURT = 0.6f

        /** 房数归一分母（判据③）。 */
        const val ROOM_NORM = 10f

        /** 庭院宽归一分母（判据③）。 */
        const val COURT_NORM = 9000f

        /** 幽居感归一上限（判据③）。 */
        const val RETREAT_MAX = 1f
    }

    /** 当前套间快照（不可变，外部只读）；未设房数时规格为区间下限哨兵。 */
    var state: Diaeta3State = Diaeta3State(
        spec = Diaeta3Spec(rooms = ROOM_MIN, courtMm = COURT_MIN),
        retreat = 0f,
        cramped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingdiaeta3Stage = Readingdiaeta3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingdiaeta3Mark = Readingdiaeta3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingdiaeta3Stats = Readingdiaeta3Stats.Empty
        private set

    /** 当前归一后的房数。 */
    private var rooms: Int = ROOM_MIN

    /** 房数是否已设置；未设置落 Empty（判据⑥）。 */
    private var roomsSet: Boolean = false

    /** 当前归一后的庭院宽（毫米）。 */
    private var courtMm: Int = COURT_MIN

    /** 庭院宽是否已设置；未设置前不触发幽居感折算与局促判定（边界守卫）。 */
    private var courtSet: Boolean = false

    /** 当前幽居感折算值。 */
    private var retreat: Float = 0f

    /** 当前是否局促。 */
    private var cramped: Boolean = false

    /** 降级置位：发生过 clamped / cramped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 为什么事件收口在这一个分派：房数/庭院宽钳制、幽居感折算与局促判定只此一处改内部规格，
     * 外部不就地改房数庭院宽，保证 Ready/Degraded/Empty/Failed 四态迁移与折算口径一致。
     */
    fun dispatch(event: Readingdiaeta3Event): Diaeta3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingdiaeta3Event.SetRooms -> onSetRooms(event.n)
            is Readingdiaeta3Event.SetCourt -> onSetCourt(event.mm)
            Readingdiaeta3Event.Reset -> onReset()
        }
    }

    private fun onSetRooms(n: Int): Diaeta3State {
        if (stage == Readingdiaeta3Stage.Failed) {
            return reject()
        }
        val clamped = n < ROOM_MIN || n > ROOM_MAX
        val roomClamped = n.coerceIn(ROOM_MIN, ROOM_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (roomsSet && rooms == roomClamped && courtMm == this.courtMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingdiaeta3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        rooms = roomClamped
        roomsSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (cramped) {
            degraded = true
            stats = stats.copy(crampedCount = stats.crampedCount + 1)
        }
        lastMark = when {
            cramped -> Readingdiaeta3Mark.CRAMPED
            clamped -> Readingdiaeta3Mark.CLAMPED
            else -> Readingdiaeta3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCourt(mm: Int): Diaeta3State {
        if (stage == Readingdiaeta3Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设房数时庭院宽动作被拒，快照保持空态。
        if (!roomsSet) {
            return reject()
        }
        val clamped = mm < COURT_MIN || mm > COURT_MAX
        val courtClamped = mm.coerceIn(COURT_MIN, COURT_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (courtSet && courtMm == courtClamped && rooms == this.rooms) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingdiaeta3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        courtMm = courtClamped
        courtSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (cramped) {
            degraded = true
            stats = stats.copy(crampedCount = stats.crampedCount + 1)
        }
        lastMark = when {
            cramped -> Readingdiaeta3Mark.CRAMPED
            clamped -> Readingdiaeta3Mark.CLAMPED
            else -> Readingdiaeta3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 幽居感 = min(1, 房数/10×0.4 + 庭院宽/9000×0.6)；局促 = 庭院宽 < 3000（判据③④）。 */
    private fun recompute() {
        if (!roomsSet) {
            retreat = 0f
            cramped = false
            return
        }
        // W586 教训：第二字段未设前不回读局促判定，避免拿默认值误判。
        if (!courtSet) {
            retreat = 0f
            cramped = false
            return
        }
        val roomPart = rooms.toFloat() / ROOM_NORM * WEIGHT_ROOM
        val courtPart = courtMm.toFloat() / COURT_NORM * WEIGHT_COURT
        val raw = roomPart + courtPart
        retreat = minOf(RETREAT_MAX, raw).coerceIn(0f, RETREAT_MAX)
        cramped = courtMm < CRAMPED_BELOW
    }

    private fun onReset(): Diaeta3State {
        rooms = ROOM_MIN
        roomsSet = false
        courtMm = COURT_MIN
        courtSet = false
        retreat = 0f
        cramped = false
        degraded = false
        stage = Readingdiaeta3Stage.Empty
        reason = null
        lastMark = Readingdiaeta3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Readingdiaeta3Stage.Failed) {
            return
        }
        stage = when {
            !roomsSet -> Readingdiaeta3Stage.Empty
            degraded -> Readingdiaeta3Stage.Degraded
            else -> Readingdiaeta3Stage.Ready
        }
    }

    private fun reject(): Diaeta3State {
        lastMark = Readingdiaeta3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：Int 字段恒有限，当前无公共路径触发；激活前须先补有限值校验。
        reason = reasonText
        stage = Readingdiaeta3Stage.Failed
        lastMark = Readingdiaeta3Mark.INVALID
    }

    private fun publish(): Diaeta3State {
        state = Diaeta3State(
            spec = Diaeta3Spec(rooms = rooms, courtMm = courtMm),
            retreat = retreat,
            cramped = cramped,
        )
        return state
    }
}
