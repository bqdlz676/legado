package io.legado.app.core.host.readingephebeum

import kotlin.math.min

/**
 * 练技厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，练习位钳制、
 * 研习强度折算与过载判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① stations 钳到 [1, 48]，越界计 clamped。
 * - ② drillRounds 钳到 [0, 20]，越界计 clamped。
 * - ③ intensity = min(1, 练习位/48×0.45 + 轮次/20×0.55)，钳到 [0, 1]。
 * - ④ drillRounds > 16 时 overloaded=true，计 overloaded。
 * - ⑤ 同位同轮幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / overloaded）/ Empty（未设练习位）/ Failed。
 */
class ReadingephebeumHost {

    private companion object {
        /** 练习位下限（判据①）。 */
        const val STATION_MIN = 1

        /** 练习位上限（判据①）。 */
        const val STATION_MAX = 48

        /** 练习位折算基准：满强度对应 48 位（判据③）。 */
        const val STATION_BASE = 48f

        /** 陪练轮次下限（判据②）。 */
        const val DRILL_MIN = 0

        /** 陪练轮次上限（判据②）。 */
        const val DRILL_MAX = 20

        /** 轮次折算基准：满强度对应 20 轮（判据③）。 */
        const val DRILL_BASE = 20f

        /** 练习位项权重（判据③）。 */
        const val STATION_WEIGHT = 0.45f

        /** 轮次项权重（判据③）。 */
        const val DRILL_WEIGHT = 0.55f

        /** 研习强度归一上限（判据③）。 */
        const val INTENSITY_MAX = 1f

        /** 过载闸门：轮次严格大于 16 判过载（判据④）。 */
        const val OVERLOAD_GATE = 16
    }

    /** 当前练技厅快照（不可变，外部只读）。 */
    var state: EphebeumState = EphebeumState(
        spec = EphebeumSpec(stations = 0, drillRounds = 0),
        intensity = 0f,
        overloaded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingephebeumStage = ReadingephebeumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingephebeumMark = ReadingephebeumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingephebeumStats = ReadingephebeumStats.Empty
        private set

    /** 当前练习位（已钳制）。 */
    private var stations: Int = 0

    /** 当前陪练轮次（已钳制）。 */
    private var drills: Int = 0

    /** 是否已设练习位（判据⑥ Empty 口径）。 */
    private var stationsKnown: Boolean = false

    /** 是否已设陪练轮次；未设前不触发过载回读，避免空数据误报。 */
    private var drillsKnown: Boolean = false

    /** 当前过载标记（快照回读）。 */
    private var overloaded: Boolean = false

    /** 当前研习强度（快照回读）。 */
    private var intensity: Float = 0f

    /** 上一条原始练习位；用于判据⑤幂等比对。 */
    private var rawStations: Int? = null

    /** 上一条原始陪练轮次；用于判据⑤幂等比对。 */
    private var rawDrills: Int? = null

    /** 降级置位：发生过 clamped / overloaded 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingephebeumEvent): EphebeumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingephebeumEvent.SetStations -> onSetStations(event.n)
            is ReadingephebeumEvent.SetDrills -> onSetDrills(event.r)
            ReadingephebeumEvent.Reset -> onReset()
        }
    }

    private fun onSetStations(n: Int): EphebeumState {
        if (stage == ReadingephebeumStage.Failed) {
            return reject()
        }
        stationsKnown = true

        // 判据⑤：连续同位同轮幂等，早退不改状态，避免重复累加过载 / 钳制计数。
        val idempotent = rawStations != null && rawStations == n && rawDrills != null && rawDrills == drills
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingephebeumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < STATION_MIN || n > STATION_MAX
        stations = n.coerceIn(STATION_MIN, STATION_MAX)
        rawStations = n
        rawDrills = drills

        recomputeIntensity()
        // 过载由轮次闸门判定：练习位事件只回读快照标记，不重复累计过载计数，避免同态双计。
        overloaded = drills > OVERLOAD_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingephebeumMark.CLAMPED
        } else {
            lastMark = ReadingephebeumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDrills(r: Int): EphebeumState {
        if (stage == ReadingephebeumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设练习位时轮次上报被拒，快照保持 Empty。
        if (!stationsKnown) {
            return reject()
        }
        drillsKnown = true

        // 判据⑤：连续同轮同位幂等，早退不改状态。
        val idempotent = rawDrills != null && rawDrills == r && rawStations != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingephebeumMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < DRILL_MIN || r > DRILL_MAX
        drills = r.coerceIn(DRILL_MIN, DRILL_MAX)
        rawDrills = r

        recomputeIntensity()
        overloaded = drills > OVERLOAD_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingephebeumMark.CLAMPED
            }
            overloaded -> {
                degraded = true
                stats = stats.copy(overloadedCount = stats.overloadedCount + 1)
                lastMark = ReadingephebeumMark.OVERLOADED
            }
            else -> lastMark = ReadingephebeumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：强度 = min(1, 练习位/48×0.45 + 轮次/20×0.55)，再钳到 [0, 1]。 */
    private fun recomputeIntensity() {
        val stationPart = stations.toFloat() / STATION_BASE * STATION_WEIGHT
        val drillPart = drills.toFloat() / DRILL_BASE * DRILL_WEIGHT
        val rawIntensity = stationPart + drillPart
        intensity = min(INTENSITY_MAX, rawIntensity.coerceIn(0f, INTENSITY_MAX))
    }

    private fun onReset(): EphebeumState {
        stations = 0
        drills = 0
        stationsKnown = false
        drillsKnown = false
        overloaded = false
        intensity = 0f
        rawStations = null
        rawDrills = null
        degraded = false
        stage = ReadingephebeumStage.Empty
        reason = null
        lastMark = ReadingephebeumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingephebeumStage.Failed) {
            return
        }
        stage = when {
            !stationsKnown -> ReadingephebeumStage.Empty
            degraded -> ReadingephebeumStage.Degraded
            else -> ReadingephebeumStage.Ready
        }
    }

    private fun reject(): EphebeumState {
        lastMark = ReadingephebeumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；本包入参均为 Int，该分支公开事件不可达，保留以对齐四态契约。
        reason = reasonText
        stage = ReadingephebeumStage.Failed
        lastMark = ReadingephebeumMark.INVALID
    }

    private fun publish(): EphebeumState {
        state = EphebeumState(
            spec = EphebeumSpec(stations = stations, drillRounds = drills),
            intensity = intensity,
            overloaded = overloaded,
        )
        return state
    }
}
