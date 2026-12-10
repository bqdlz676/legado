package io.legado.app.core.host.readinggallery

import io.legado.app.core.host.readinggallery.GallerySpec
import io.legado.app.core.host.readinggallery.GalleryState
import io.legado.app.core.host.readinggallery.ReadinggalleryEvent
import io.legado.app.core.host.readinggallery.ReadinggalleryMark
import io.legado.app.core.host.readinggallery.ReadinggalleryStage
import io.legado.app.core.host.readinggallery.ReadinggalleryStats
import kotlin.math.abs
import kotlin.math.min

/**
 * 阅读画廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，间距 / 视距钳制、
 * 舒适度折算与局促判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① paintingGapDp 钳到 [100, 800]，越界计 clamped。
 * - ② viewDistanceDp 钳到 [300, 1600]，越界计 clamped。
 * - ③ comfort = min(1, (1 − |视距−间距×2|/1600) × 0.7 + 间距/800 × 0.3)，钳到 [0, 1]。
 * - ④ comfort < 0.25 时 cramped=true，计 cramped。
 * - ⑤ 同间距同视距幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / cramped）/ Empty（未设间距）/ Failed。
 */
class ReadinggalleryHost {

    private companion object {
        /** 挂画间距下限 dp（判据①）。 */
        const val GAP_MIN = 100f

        /** 挂画间距上限 dp（判据①）。 */
        const val GAP_MAX = 800f

        /** 视距下限 dp（判据②）。 */
        const val DIST_MIN = 300f

        /** 视距上限 dp（判据②）。 */
        const val DIST_MAX = 1600f

        /** 间距项满档基准 dp（判据③）。 */
        const val GAP_BASE = 800f

        /** 间距项权重（判据③）。 */
        const val GAP_WEIGHT = 0.3f

        /** 视距与间距匹配基准跨度 dp（判据③）。 */
        const val DISTANCE_SPAN = 1600f

        /** 匹配项权重（判据③）。 */
        const val DISTANCE_WEIGHT = 0.7f

        /** 舒适度下限（判据③）。 */
        const val COMFORT_MIN = 0f

        /** 舒适度上限（判据③）。 */
        const val COMFORT_MAX = 1f

        /** 局促闸门：舒适度严格小于才局促（判据④）。 */
        const val CRAMPED_COMFORT = 0.25f
    }

    /** 当前画廊快照（不可变，外部只读）。 */
    var state: GalleryState = GalleryState(
        spec = GallerySpec(paintingGapDp = 0f, viewDistanceDp = 0f),
        comfort = 0f,
        cramped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadinggalleryStage = ReadinggalleryStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadinggalleryMark = ReadinggalleryMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadinggalleryStats = ReadinggalleryStats.Empty
        private set

    /** 当前间距（已钳制）。 */
    private var gap: Float = 0f

    /** 当前视距（已钳制）。 */
    private var distance: Float = 0f

    /** 是否已设间距（判据⑥ Empty 口径）。 */
    private var gapKnown: Boolean = false

    /** 当前局促标记（快照回读）。 */
    private var cramped: Boolean = false

    /** 当前舒适度（快照回读）。 */
    private var comfort: Float = 0f

    /** 上一条原始间距；用于判据⑤幂等比对。 */
    private var rawGap: Float? = null

    /** 上一条原始视距；用于判据⑤幂等比对。 */
    private var rawDistance: Float? = null

    /** 降级置位：发生过 clamped / cramped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadinggalleryEvent): GalleryState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadinggalleryEvent.SetGap -> onSetGap(event.g)
            is ReadinggalleryEvent.SetDistance -> onSetDistance(event.d)
            ReadinggalleryEvent.Reset -> onReset()
        }
    }

    private fun onSetGap(g: Float): GalleryState {
        if (stage == ReadinggalleryStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("挂画间距非有限值：$g")
            return state
        }
        gapKnown = true

        // 判据⑤：连续同间距同视距幂等，早退不改状态，避免重复累加局促 / 钳制计数。
        val idempotent = rawGap != null && rawGap == g &&
            rawDistance != null && rawDistance == distance
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinggalleryMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < GAP_MIN || g > GAP_MAX
        gap = g.coerceIn(GAP_MIN, GAP_MAX)
        rawGap = g
        rawDistance = distance

        recomputeComfort()
        val wasCramped = cramped
        cramped = comfort < CRAMPED_COMFORT
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadinggalleryMark.CLAMPED
            }
            cramped && !wasCramped -> {
                degraded = true
                stats = stats.copy(crampedCount = stats.crampedCount + 1)
                lastMark = ReadinggalleryMark.CRAMPED
            }
            cramped -> {
                degraded = true
                lastMark = ReadinggalleryMark.CRAMPED
            }
            else -> lastMark = ReadinggalleryMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDistance(d: Float): GalleryState {
        if (stage == ReadinggalleryStage.Failed) {
            return reject()
        }
        // 判据⑥：未设间距时视距上报被拒，快照保持 Empty。
        if (!gapKnown) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("视距非有限值：$d")
            return state
        }

        // 判据⑤：连续同视距同间距幂等，早退不改状态。
        val idempotent = rawGap != null && rawDistance != null && rawDistance == d
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinggalleryMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < DIST_MIN || d > DIST_MAX
        distance = d.coerceIn(DIST_MIN, DIST_MAX)
        rawDistance = d

        recomputeComfort()
        val wasCramped = cramped
        cramped = comfort < CRAMPED_COMFORT
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadinggalleryMark.CLAMPED
            }
            cramped && !wasCramped -> {
                degraded = true
                stats = stats.copy(crampedCount = stats.crampedCount + 1)
                lastMark = ReadinggalleryMark.CRAMPED
            }
            cramped -> {
                degraded = true
                lastMark = ReadinggalleryMark.CRAMPED
            }
            else -> lastMark = ReadinggalleryMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): GalleryState {
        gap = 0f
        distance = 0f
        gapKnown = false
        cramped = false
        comfort = 0f
        rawGap = null
        rawDistance = null
        degraded = false
        stage = ReadinggalleryStage.Empty
        reason = null
        lastMark = ReadinggalleryMark.PLAIN
        return publish()
    }

    /** 判据③：匹配项 ×0.7 + 间距项 ×0.3，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeComfort() {
        val distanceGap = abs(distance - gap * 2f) / DISTANCE_SPAN
        val matchPart = (1f - distanceGap) * DISTANCE_WEIGHT
        val gapPart = gap / GAP_BASE * GAP_WEIGHT
        val rawComfort = matchPart + gapPart
        comfort = min(COMFORT_MAX, rawComfort.coerceIn(COMFORT_MIN, COMFORT_MAX))
    }

    private fun refreshStage() {
        if (stage == ReadinggalleryStage.Failed) {
            return
        }
        stage = when {
            !gapKnown -> ReadinggalleryStage.Empty
            degraded -> ReadinggalleryStage.Degraded
            else -> ReadinggalleryStage.Ready
        }
    }

    private fun reject(): GalleryState {
        lastMark = ReadinggalleryMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadinggalleryStage.Failed
        lastMark = ReadinggalleryMark.INVALID
    }

    private fun publish(): GalleryState {
        state = GalleryState(
            spec = GallerySpec(paintingGapDp = gap, viewDistanceDp = distance),
            comfort = comfort,
            cramped = cramped,
        )
        return state
    }
}
