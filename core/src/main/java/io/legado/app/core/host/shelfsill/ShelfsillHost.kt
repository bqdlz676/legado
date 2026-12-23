package io.legado.app.core.host.shelfsill

import io.legado.app.core.host.shelfsill.SillSpec
import io.legado.app.core.host.shelfsill.SillState
import io.legado.app.core.host.shelfsill.ShelfsillEvent
import io.legado.app.core.host.shelfsill.ShelfsillMark
import io.legado.app.core.host.shelfsill.ShelfsillStage
import io.legado.app.core.host.shelfsill.ShelfsillStats
import kotlin.math.min

/**
 * 窗台板状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，深度钳制、
 * 便利折算与遮光判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① sillDepthMm 钳到 [60, 400]，越界计 clamped。
 * - ② windowHeightMm 钳到 [300, 1800]，越界计 clamped。
 * - ③ convenience = min(1, sillDepthMm/400 × 0.6 + windowHeightMm/1800 × 0.4)，钳到 [0,1]。
 * - ④ sillDepthMm > 300 且 windowHeightMm < 600 时 shading=true，计 shading。
 * - ⑤ 同深同窗高幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / shading）/ Empty（未设窗台深）/ Failed。
 */
class ShelfsillHost {

    private companion object {
        /** 窗台深下限（判据①）。 */
        const val DEPTH_MIN = 60f

        /** 窗台深上限（判据①）。 */
        const val DEPTH_MAX = 400f

        /** 窗洞高下限（判据②）。 */
        const val HEIGHT_MIN = 300f

        /** 窗洞高上限（判据②）。 */
        const val HEIGHT_MAX = 1800f

        /** 遮光深阈值：深度严格大于该值才可能遮光（判据④）。 */
        const val SHADING_DEPTH = 300f

        /** 遮光高阈值：窗高严格小于该值才可能遮光（判据④）。 */
        const val SHADING_HEIGHT = 600f
    }

    /** 当前窗台板快照（不可变，外部只读）。 */
    var state: SillState = SillState(
        spec = SillSpec(sillDepthMm = DEPTH_MIN, windowHeightMm = 0f),
        convenience = 0f,
        shading = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfsillStage = ShelfsillStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfsillMark = ShelfsillMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfsillStats = ShelfsillStats.Empty
        private set

    /** 当前窗台深（已钳制）。 */
    private var depth: Float = DEPTH_MIN

    /** 当前窗洞高（已钳制）。 */
    private var height: Float = 0f

    /** 是否已设窗台深（判据⑥ Empty 口径）。 */
    private var depthKnown: Boolean = false

    /** 窗洞高是否已上报；遮光判定需两维齐套（判据④）。 */
    private var heightKnown: Boolean = false

    /** 当前遮光标记（快照回读）。 */
    private var shading: Boolean = false

    /** 当前便利度（快照回读）。 */
    private var convenience: Float = 0f

    /** 上一条原始窗台深；用于判据⑤幂等比对。 */
    private var rawDepth: Float? = null

    /** 上一条原始窗洞高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 降级置位：发生过 clamped / shading 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfsillEvent): SillState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfsillEvent.SetDepth -> onSetDepth(event.d)
            is ShelfsillEvent.SetWindow -> onSetWindow(event.h)
            ShelfsillEvent.Reset -> onReset()
        }
    }

    private fun onSetDepth(d: Float): SillState {
        if (stage == ShelfsillStage.Failed) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("窗台深非有限值：$d")
            return state
        }
        depthKnown = true

        // 判据⑤：连续同深幂等（窗高未动），早退不改状态，避免重复累加遮光 / 钳制计数。
        val idempotent = rawDepth != null && rawDepth == d
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfsillMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < DEPTH_MIN || d > DEPTH_MAX
        depth = d.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = d

        recomputeConvenience()
        // 判据④：次维未上报时不据默认零值判遮光；齐套后按 false→true 跃迁落账一次。
        val wasShading = shading
        val shadingNow = heightKnown && depth > SHADING_DEPTH && height < SHADING_HEIGHT
        shading = shadingNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfsillMark.CLAMPED
            }
            shadingNow -> {
                degraded = true
                if (!wasShading) {
                    stats = stats.copy(shadingCount = stats.shadingCount + 1)
                }
                lastMark = ShelfsillMark.SHADING
            }
            else -> lastMark = ShelfsillMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWindow(h: Float): SillState {
        if (stage == ShelfsillStage.Failed) {
            return reject()
        }
        // 判据⑥：未设窗台深时窗高上报被拒，快照保持 Empty。
        if (!depthKnown) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("窗洞高非有限值：$h")
            return state
        }

        // 判据⑤：连续同窗高幂等（窗台深未动），早退不改状态。
        val idempotent = rawHeight != null && rawHeight == h
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfsillMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        height = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = h
        heightKnown = true

        recomputeConvenience()
        val wasShading = shading
        val shadingNow = depth > SHADING_DEPTH && height < SHADING_HEIGHT
        shading = shadingNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfsillMark.CLAMPED
            }
            shadingNow -> {
                degraded = true
                if (!wasShading) {
                    stats = stats.copy(shadingCount = stats.shadingCount + 1)
                }
                lastMark = ShelfsillMark.SHADING
            }
            else -> lastMark = ShelfsillMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SillState {
        depth = DEPTH_MIN
        height = 0f
        depthKnown = false
        heightKnown = false
        shading = false
        convenience = 0f
        rawDepth = null
        rawHeight = null
        degraded = false
        stage = ShelfsillStage.Empty
        reason = null
        lastMark = ShelfsillMark.PLAIN
        return publish()
    }

    /** 判据③：便利度 = min(1, 深/400 × 0.6 + 高/1800 × 0.4)，再钳到 [0,1]。 */
    private fun recomputeConvenience() {
        val depthPart = depth / DEPTH_MAX * 0.6f
        val heightPart = height / HEIGHT_MAX * 0.4f
        convenience = min(1f, depthPart + heightPart).coerceIn(0f, 1f)
    }

    private fun refreshStage() {
        if (stage == ShelfsillStage.Failed) {
            return
        }
        stage = when {
            !depthKnown -> ShelfsillStage.Empty
            degraded -> ShelfsillStage.Degraded
            else -> ShelfsillStage.Ready
        }
    }

    private fun reject(): SillState {
        lastMark = ShelfsillMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfsillStage.Failed
        lastMark = ShelfsillMark.INVALID
    }

    private fun publish(): SillState {
        state = SillState(
            spec = SillSpec(sillDepthMm = depth, windowHeightMm = height),
            convenience = convenience,
            shading = shading,
        )
        return state
    }
}
