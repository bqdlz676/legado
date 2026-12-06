package io.legado.app.core.host.readingatrium2

/**
 * 中庭状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，在席人数上下限、
 * 天窗钳制与登顶判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、无协程 / IO / 日志 / 时间 / 随机）。
 *
 * 迁移要点（对应派单判据）：
 * - ① floorLevels ∈ [1, 30]，构造时由规格校验。
 * - ② skylightLevel ∈ [0, 1]，越界事件钳回区间并计 clamped。
 * - ③ occupied ∈ [0, floorLevels]，Ascend +1 封顶、Descend -1 落地 0。
 * - ④ occupied >= floorLevels 入 Top。
 * - ⑤ 连续同参幂等，计 idempotent。
 * - ⑥ Ground / Ascending / Top / Sealed 四态穷尽。
 */
class Readingatrium2Host(initial: AtriumSpec) {

    private companion object {
        /** 天窗开度下限（判据②）。 */
        const val SKYLIGHT_MIN = 0f

        /** 天窗开度上限（判据②）。 */
        const val SKYLIGHT_MAX = 1f

        /** 在席人数落地下界（判据③）。 */
        const val OCCUPIED_MIN = 0
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: AtriumSpec = initial

    /** 当前在席人数（已钳到 [0, floorLevels]）。 */
    private var occupied: Int = OCCUPIED_MIN

    /** 当前日照量（随天窗开度钳到 [0, 1]）。 */
    private var daylight: Float = seed.skylightLevel

    /** 上一条原始天窗开度；判据⑤幂等比对。 */
    private var rawSkylight: Float? = null

    /** 宿主显式状态：Ground / Ascending / Top / Sealed。 */
    var stage: AtriumStage = AtriumStage.Ground
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: AtriumMark = AtriumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingatrium2Stats = Readingatrium2Stats.Empty
        private set

    /** 当前中庭快照（不可变，外部只读）。 */
    val state: AtriumState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: AtriumEvent): AtriumState {
        stats = stats.bump("eventTotal")
        return when (event) {
            AtriumEvent.Ascend -> onAscend()
            AtriumEvent.Descend -> onDescend()
            is AtriumEvent.SetSkylight -> onSetSkylight(event.l)
            AtriumEvent.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): AtriumState = AtriumState(
        spec = AtriumSpec(floorLevels = seed.floorLevels, skylightLevel = daylight),
        occupied = occupied,
        daylight = daylight,
    )

    private fun onAscend(): AtriumState {
        // 判据③：已到楼层上限，再登楼幂等，人数不再加。
        if (occupied >= seed.floorLevels) {
            stats = stats.bump("idempotentCount")
            lastMark = AtriumMark.IDEMPOTENT
            return snapshot()
        }
        occupied += 1
        stats = stats.bump("successCount")
        // 判据④：occupied >= floorLevels 入 Top。
        if (occupied >= seed.floorLevels) {
            stage = AtriumStage.Top
            lastMark = AtriumMark.TOP
            stats = stats.bump("topCount")
        } else {
            stage = AtriumStage.Ascending
            lastMark = AtriumMark.PLAIN
        }
        return snapshot()
    }

    private fun onDescend(): AtriumState {
        // 判据③：已落地为 0，再下楼幂等，人数不再减。
        if (occupied <= OCCUPIED_MIN) {
            stats = stats.bump("idempotentCount")
            lastMark = AtriumMark.IDEMPOTENT
            return snapshot()
        }
        occupied -= 1
        stats = stats.bump("successCount")
        stage = if (occupied == OCCUPIED_MIN) AtriumStage.Ground else AtriumStage.Ascending
        lastMark = AtriumMark.PLAIN
        return snapshot()
    }

    private fun onSetSkylight(l: Float): AtriumState {
        if (!l.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同开度幂等，早退不改状态，避免重复累计钳制计数。
        val idempotent = rawSkylight != null && rawSkylight == l
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = AtriumMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = l < SKYLIGHT_MIN || l > SKYLIGHT_MAX
        daylight = l.coerceIn(SKYLIGHT_MIN, SKYLIGHT_MAX)
        rawSkylight = l
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = AtriumMark.CLAMPED
        } else {
            lastMark = AtriumMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onReset(): AtriumState {
        occupied = OCCUPIED_MIN
        daylight = seed.skylightLevel
        rawSkylight = null
        stage = AtriumStage.Sealed
        lastMark = AtriumMark.PLAIN
        return snapshot()
    }

    private fun invalid(): AtriumState {
        // 非有限输入进 INVALID 收口，不计 rejectedCount；拒数只记空态 / 非法下被挡回的动作。
        lastMark = AtriumMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }
}
