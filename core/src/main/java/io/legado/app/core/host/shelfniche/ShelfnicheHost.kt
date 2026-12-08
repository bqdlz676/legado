package io.legado.app.core.host.shelfniche

import io.legado.app.core.host.shelfniche.NicheSpec
import io.legado.app.core.host.shelfniche.NicheState
import io.legado.app.core.host.shelfniche.ShelfnicheEvent
import io.legado.app.core.host.shelfniche.ShelfnicheMark
import io.legado.app.core.host.shelfniche.ShelfnicheStage
import io.legado.app.core.host.shelfniche.ShelfnicheStats
import kotlin.math.min

/**
 * 壁龛位状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，龛深 / 龛宽钳制、
 * 余裕度折算与塞满判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① nicheDepthMm 钳到 [100, 500]，越界计 clamped。
 * - ② nicheWidthMm 钳到 [100, 800]，越界计 clamped。
 * - ③ margin = min(1, nicheDepthMm/500 × 0.5 + nicheWidthMm/800 × 0.5)，钳到 [0, 1]。
 * - ④ margin < 0.2 时 jammed=true，计 jammed。
 * - ⑤ 同深同宽幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / jammed）/ Empty（未设龛深）/ Failed。
 */
class ShelfnicheHost {

    private companion object {
        /** 龛深下限（毫米，判据①）。 */
        const val DEPTH_MIN = 100f

        /** 龛深上限（毫米，判据①）。 */
        const val DEPTH_MAX = 500f

        /** 龛宽下限（毫米，判据②）。 */
        const val WIDTH_MIN = 100f

        /** 龛宽上限（毫米，判据②）。 */
        const val WIDTH_MAX = 800f

        /** 龛深折算基准：500mm 时深项为 1（判据③）。 */
        const val DEPTH_BASE = 500f

        /** 龛宽折算基准：800mm 时宽项为 1（判据③）。 */
        const val WIDTH_BASE = 800f

        /** 龛深项权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.5f

        /** 龛宽项权重（判据③）。 */
        const val WIDTH_WEIGHT = 0.5f

        /** 余裕度下限（判据③）。 */
        const val MARGIN_MIN = 0f

        /** 余裕度上限（判据③）。 */
        const val MARGIN_MAX = 1f

        /** 塞满闸门：余裕度严格小于 0.2 才判塞满（判据④）。 */
        const val JAMMED_GATE = 0.2f
    }

    /** 当前壁龛快照（不可变，外部只读）。 */
    var state: NicheState = NicheState(
        spec = NicheSpec(nicheDepthMm = DEPTH_MIN, nicheWidthMm = WIDTH_MIN),
        margin = 0f,
        jammed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfnicheStage = ShelfnicheStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfnicheMark = ShelfnicheMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfnicheStats = ShelfnicheStats.Empty
        private set

    /** 当前龛深（已钳制）。 */
    private var depthMm: Float = DEPTH_MIN

    /** 当前龛宽（已钳制）。 */
    private var widthMm: Float = WIDTH_MIN

    /** 是否已设龛深（判据⑥ Empty 口径）。 */
    private var depthKnown: Boolean = false

    /** 是否已设龛宽；未设前不触发塞满标记，避免空数据误报。 */
    private var widthKnown: Boolean = false

    /** 当前塞满标记（快照回读）。 */
    private var jammed: Boolean = false

    /** 当前余裕度（快照回读）。 */
    private var margin: Float = 0f

    /** 上一条原始龛深；用于判据⑤幂等比对。 */
    private var rawDepth: Float? = null

    /** 上一条原始龛宽；用于判据⑤幂等比对。 */
    private var rawWidth: Float? = null

    /** 降级置位：发生过 clamped / jammed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfnicheEvent): NicheState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfnicheEvent.SetDepth -> onSetDepth(event.d)
            is ShelfnicheEvent.SetWidth -> onSetWidth(event.w)
            ShelfnicheEvent.Reset -> onReset()
        }
    }

    private fun onSetDepth(d: Float): NicheState {
        if (stage == ShelfnicheStage.Failed) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("龛深非有限值：$d")
            return state
        }
        depthKnown = true

        // 判据⑤：连续同深同宽幂等，早退不改状态，避免重复累加塞满 / 钳制计数。
        val idempotent = rawDepth != null && rawDepth == d && rawWidth != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfnicheMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < DEPTH_MIN || d > DEPTH_MAX
        depthMm = d.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = d

        recomputeMargin()
        // 塞满由龛宽闸门共同判定：龛深事件只回读快照标记，不重复累计塞满计数，避免同态双计。
        jammed = widthKnown && margin < JAMMED_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfnicheMark.CLAMPED
        } else {
            lastMark = ShelfnicheMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWidth(w: Float): NicheState {
        if (stage == ShelfnicheStage.Failed) {
            return reject()
        }
        // 判据⑥：未设龛深时龛宽上报被拒，快照保持 Empty。
        if (!depthKnown) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("龛宽非有限值：$w")
            return state
        }
        widthKnown = true

        // 判据⑤：连续同宽同深幂等，早退不改状态。
        val idempotent = rawDepth != null && rawWidth != null && rawWidth == w
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfnicheMark.IDEMPOTENT
            return publish()
        }

        val clamped = w < WIDTH_MIN || w > WIDTH_MAX
        widthMm = w.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = w

        recomputeMargin()
        jammed = margin < JAMMED_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfnicheMark.CLAMPED
            }
            jammed -> {
                degraded = true
                stats = stats.copy(jammedCount = stats.jammedCount + 1)
                lastMark = ShelfnicheMark.JAMMED
            }
            else -> lastMark = ShelfnicheMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：余裕度 = min(1, 深/500×0.5 + 宽/800×0.5)，再钳到 [0, 1]。 */
    private fun recomputeMargin() {
        val depthPart = depthMm / DEPTH_BASE * DEPTH_WEIGHT
        val widthPart = widthMm / WIDTH_BASE * WIDTH_WEIGHT
        val rawMargin = depthPart + widthPart
        margin = min(MARGIN_MAX, rawMargin.coerceIn(MARGIN_MIN, MARGIN_MAX))
    }

    private fun onReset(): NicheState {
        depthMm = DEPTH_MIN
        widthMm = WIDTH_MIN
        depthKnown = false
        widthKnown = false
        jammed = false
        margin = 0f
        rawDepth = null
        rawWidth = null
        degraded = false
        stage = ShelfnicheStage.Empty
        reason = null
        lastMark = ShelfnicheMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfnicheStage.Failed) {
            return
        }
        stage = when {
            !depthKnown -> ShelfnicheStage.Empty
            degraded -> ShelfnicheStage.Degraded
            else -> ShelfnicheStage.Ready
        }
    }

    private fun reject(): NicheState {
        lastMark = ShelfnicheMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfnicheStage.Failed
        lastMark = ShelfnicheMark.INVALID
    }

    private fun publish(): NicheState {
        state = NicheState(
            spec = NicheSpec(nicheDepthMm = depthMm, nicheWidthMm = widthMm),
            margin = margin,
            jammed = jammed,
        )
        return state
    }
}
