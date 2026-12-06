package io.legado.app.core.host.readingcollegium2

/**
 * 共读院状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，入座 / 离座封顶落地、
 * 肃静度钳制与满员判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① seatCount 钳到 [1, 60]，构造入口一次收口。
 * - ② quietLevel 钳到 [0, 1]，越界计 clamped。
 * - ③ occupied ∈ [0, seatCount]：Enter +1 封顶，Leave -1 落地 0。
 * - ④ occupied >= seatCount 入 Full。
 * - ⑤ 满员再 Enter 不变、空馆再 Leave 不变，计 idempotent。
 * - ⑥ Empty / Gathering / Full / Closed 四态穷尽。
 */
class ReadingcollegiumHost(initial: CollegiumSpec) {

    private companion object {
        /** 座席数下限（判据①）。 */
        const val SEAT_MIN = 1

        /** 座席数上限（判据①）。 */
        const val SEAT_MAX = 60

        /** 肃静度下限（判据②）。 */
        const val QUIET_MIN = 0f

        /** 肃静度上限（判据②）。 */
        const val QUIET_MAX = 1f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: CollegiumSpec = clampSpec(initial)

    /** 当前在院人数（判据③口径）。 */
    private var occupied: Int = 0

    /** 当前肃静度回读（快照回读）。 */
    private var hush: Float = seed.quietLevel

    /** 上一条原始肃静度；判据⑤幂等比对。 */
    private var rawQuiet: Float? = null

    /** 宿主显式状态：Empty / Gathering / Full / Closed。 */
    var stage: CollegiumStage = CollegiumStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CollegiumMark = CollegiumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcollegiumStats = ReadingcollegiumStats.Empty
        private set

    /** 当前共读院快照（不可变，外部只读）。 */
    val state: CollegiumState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcollegiumEvent): CollegiumState {
        stats = stats.bump("eventTotal")
        return when (event) {
            ReadingcollegiumEvent.Enter -> onEnter()
            ReadingcollegiumEvent.Leave -> onLeave()
            is ReadingcollegiumEvent.SetQuiet -> onSetQuiet(event.q)
            ReadingcollegiumEvent.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): CollegiumState = CollegiumState(
        spec = CollegiumSpec(seatCount = seed.seatCount, quietLevel = hush),
        occupied = occupied,
        hush = hush,
    )

    private fun onEnter(): CollegiumState {
        // 判据⑤：满员再 Enter 不变，早退不改状态。
        if (occupied >= seed.seatCount) {
            stats = stats.bump("idempotentCount")
            lastMark = CollegiumMark.IDEMPOTENT
            return snapshot()
        }
        occupied = (occupied + 1).coerceAtMost(seed.seatCount)
        stats = stats.bump("successCount")
        refreshStage()
        return snapshot()
    }

    private fun onLeave(): CollegiumState {
        // 判据⑤：空馆再 Leave 不变，早退不改状态。
        if (occupied <= 0) {
            stats = stats.bump("idempotentCount")
            lastMark = CollegiumMark.IDEMPOTENT
            return snapshot()
        }
        occupied = (occupied - 1).coerceAtLeast(0)
        stats = stats.bump("successCount")
        refreshStage()
        return snapshot()
    }

    private fun onSetQuiet(q: Float): CollegiumState {
        if (!q.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同肃静度幂等，早退不改状态。
        val idempotent = rawQuiet != null && rawQuiet == q
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = CollegiumMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = q < QUIET_MIN || q > QUIET_MAX
        hush = q.coerceIn(QUIET_MIN, QUIET_MAX)
        rawQuiet = q
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = CollegiumMark.CLAMPED
        } else {
            lastMark = CollegiumMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onReset(): CollegiumState {
        occupied = 0
        hush = seed.quietLevel
        rawQuiet = null
        stage = CollegiumStage.Closed
        lastMark = CollegiumMark.PLAIN
        return snapshot()
    }

    /** 判据④：occupied >= seatCount 入 Full；有人未满 Gathering；空馆 Empty。 */
    private fun refreshStage() {
        when {
            occupied >= seed.seatCount -> {
                stage = CollegiumStage.Full
                lastMark = CollegiumMark.FULL
                stats = stats.bump("fullCount")
            }
            occupied > 0 -> stage = CollegiumStage.Gathering
            else -> stage = CollegiumStage.Empty
        }
    }

    private fun invalid(): CollegiumState {
        // 非有限输入进 INVALID 收口，不计 rejectedCount；拒数只记空态 / 非法下被挡回的动作。
        lastMark = CollegiumMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    private fun clampSpec(spec: CollegiumSpec): CollegiumSpec = CollegiumSpec(
        seatCount = spec.seatCount.coerceIn(SEAT_MIN, SEAT_MAX),
        quietLevel = spec.quietLevel.coerceIn(QUIET_MIN, QUIET_MAX),
    )
}
