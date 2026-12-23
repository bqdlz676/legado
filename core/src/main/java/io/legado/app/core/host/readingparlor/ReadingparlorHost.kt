package io.legado.app.core.host.readingparlor

import io.legado.app.core.host.readingparlor.ParlorSpec
import io.legado.app.core.host.readingparlor.ParlorState
import io.legado.app.core.host.readingparlor.ReadingparlorEvent
import io.legado.app.core.host.readingparlor.ReadingparlorMark
import io.legado.app.core.host.readingparlor.ReadingparlorStage
import io.legado.app.core.host.readingparlor.ReadingparlorStats
import kotlin.math.abs
import kotlin.math.min

/**
 * 起居室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，座距 / 书墙比钳制、
 * 舒适度折算与局促判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① seatingDistanceDp 钳到 [400, 2000]，越界计 clamped。
 * - ② bookWallRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ cosiness = min(1, (1 − |座距−1200|/2000)×0.5 + 书墙比×0.5)，钳到 [0, 1]。
 * - ④ cosiness < 0.25 时 cramped=true，计 cramped。
 * - ⑤ 同距同比幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / cramped）/ Empty（未设座距）/ Failed。
 */
class ReadingparlorHost {

    private companion object {
        /** 座距下限（dp，判据①）。 */
        const val DIST_MIN = 400f

        /** 座距上限（dp，判据①）。 */
        const val DIST_MAX = 2000f

        /** 书墙比下限（判据②）。 */
        const val WALL_MIN = 0f

        /** 书墙比上限（判据②）。 */
        const val WALL_MAX = 1f

        /** 座距居中基准：1200dp 时座距项为 1（判据③）。 */
        const val DIST_CENTER = 1200f

        /** 座距跨度基准：与居中距之差按 2000dp 归一（判据③）。 */
        const val DIST_SPAN = 2000f

        /** 座距项权重（判据③）。 */
        const val DIST_WEIGHT = 0.5f

        /** 书墙比项权重（判据③）。 */
        const val WALL_WEIGHT = 0.5f

        /** 舒适度下限（判据③）。 */
        const val COSY_MIN = 0f

        /** 舒适度上限（判据③）。 */
        const val COSY_MAX = 1f

        /** 局促闸门：舒适度严格小于 0.25 才判局促（判据④）。 */
        const val CRAMP_GATE = 0.25f
    }

    /** 当前起居室快照（不可变，外部只读）。 */
    var state: ParlorState = ParlorState(
        spec = ParlorSpec(seatingDistanceDp = DIST_MIN, bookWallRatio = WALL_MIN),
        cosiness = 0f,
        cramped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingparlorStage = ReadingparlorStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingparlorMark = ReadingparlorMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingparlorStats = ReadingparlorStats.Empty
        private set

    /** 当前座距（已钳制）。 */
    private var distance: Float = DIST_MIN

    /** 当前书墙比（已钳制）。 */
    private var wallRatio: Float = WALL_MIN

    /** 是否已设座距（判据⑥ Empty 口径）。 */
    private var distKnown: Boolean = false

    /** 是否已设书墙比；未设前不触发局促标记，避免空数据误报。 */
    private var wallKnown: Boolean = false

    /** 当前局促标记（快照回读）。 */
    private var cramped: Boolean = false

    /** 当前舒适度（快照回读）。 */
    private var cosiness: Float = 0f

    /** 上一条原始座距；用于判据⑤幂等比对。 */
    private var rawDistance: Float? = null

    /** 上一条原始书墙比；用于判据⑤幂等比对。 */
    private var rawWall: Float? = null

    /** 降级置位：发生过 clamped / cramped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingparlorEvent): ParlorState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingparlorEvent.SetDistance -> onSetDistance(event.d)
            is ReadingparlorEvent.SetWall -> onSetWall(event.r)
            ReadingparlorEvent.Reset -> onReset()
        }
    }

    private fun onSetDistance(d: Float): ParlorState {
        if (stage == ReadingparlorStage.Failed) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("座距非有限值：$d")
            return state
        }
        distKnown = true

        // 判据⑤：连续同距同比幂等，早退不改状态，避免重复累加局促 / 钳制计数。
        val idempotent = rawDistance != null && rawDistance == d && rawWall != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingparlorMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < DIST_MIN || d > DIST_MAX
        distance = d.coerceIn(DIST_MIN, DIST_MAX)
        rawDistance = d

        recomputeCosiness()
        // 局促由书墙比共同判定：座距事件只回读快照标记，不重复累计局促计数，避免同态双计。
        cramped = wallKnown && cosiness < CRAMP_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingparlorMark.CLAMPED
        } else {
            lastMark = ReadingparlorMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWall(r: Float): ParlorState {
        if (stage == ReadingparlorStage.Failed) {
            return reject()
        }
        // 判据⑥：未设座距时书墙比上报被拒，快照保持 Empty。
        if (!distKnown) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("书墙比非有限值：$r")
            return state
        }
        wallKnown = true

        // 判据⑤：连续同比同距幂等，早退不改状态。
        val idempotent = rawDistance != null && rawWall != null && rawWall == r
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingparlorMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < WALL_MIN || r > WALL_MAX
        wallRatio = r.coerceIn(WALL_MIN, WALL_MAX)
        rawWall = r

        recomputeCosiness()
        cramped = cosiness < CRAMP_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingparlorMark.CLAMPED
            }
            cramped -> {
                degraded = true
                stats = stats.copy(crampedCount = stats.crampedCount + 1)
                lastMark = ReadingparlorMark.CRAMPED
            }
            else -> lastMark = ReadingparlorMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：舒适度 = min(1, (1 − |距−1200|/2000)×0.5 + 墙比×0.5)，再钳到 [0, 1]。 */
    private fun recomputeCosiness() {
        val distancePart = (1f - abs(distance - DIST_CENTER) / DIST_SPAN) * DIST_WEIGHT
        val wallPart = wallRatio * WALL_WEIGHT
        val rawCosiness = distancePart + wallPart
        cosiness = min(COSY_MAX, rawCosiness.coerceIn(COSY_MIN, COSY_MAX))
    }

    private fun onReset(): ParlorState {
        distance = DIST_MIN
        wallRatio = WALL_MIN
        distKnown = false
        wallKnown = false
        cramped = false
        cosiness = 0f
        rawDistance = null
        rawWall = null
        degraded = false
        stage = ReadingparlorStage.Empty
        reason = null
        lastMark = ReadingparlorMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingparlorStage.Failed) {
            return
        }
        stage = when {
            !distKnown -> ReadingparlorStage.Empty
            degraded -> ReadingparlorStage.Degraded
            else -> ReadingparlorStage.Ready
        }
    }

    private fun reject(): ParlorState {
        lastMark = ReadingparlorMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingparlorStage.Failed
        lastMark = ReadingparlorMark.INVALID
    }

    private fun publish(): ParlorState {
        state = ParlorState(
            spec = ParlorSpec(seatingDistanceDp = distance, bookWallRatio = wallRatio),
            cosiness = cosiness,
            cramped = cramped,
        )
        return state
    }
}
