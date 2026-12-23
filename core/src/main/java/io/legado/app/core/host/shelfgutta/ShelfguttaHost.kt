package io.legado.app.core.host.shelfgutta

import io.legado.app.core.host.shelfgutta.GuttaSpec
import io.legado.app.core.host.shelfgutta.GuttaState
import io.legado.app.core.host.shelfgutta.ShelfguttaEvent
import io.legado.app.core.host.shelfgutta.ShelfguttaMark
import io.legado.app.core.host.shelfgutta.ShelfguttaStage
import io.legado.app.core.host.shelfgutta.ShelfguttaStats
import kotlin.math.min

/**
 * 檐口滴水状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，间距 / 槽深钳制、
 * 排水效率折算与溢出判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① dropSpacingMm 钳到 [4, 80]，越界计 clamped。
 * - ② channelDepthMm 钳到 [2, 30]，越界计 clamped。
 * - ③ drainage = min(1, (80 - 间距)/76×0.6 + 槽深/30×0.4)，钳到 [0, 1]。
 * - ④ channelDepthMm < 5f 时 overflowing=true，计 overflowing。
 * - ⑤ 同间距同槽深幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / overflowing）/ Empty（未设间距）/ Failed。
 */
class ShelfguttaHost {

    private companion object {
        /** 滴水间距下限（毫米，判据①）。 */
        const val SPACING_MIN = 4f

        /** 滴水间距上限（毫米，判据①）。 */
        const val SPACING_MAX = 80f

        /** 间距折算基准：4mm 时间距项分子为 76（判据③）。 */
        const val SPACING_BASE = 76f

        /** 槽深下限（毫米，判据②）。 */
        const val DEPTH_MIN = 2f

        /** 槽深上限（毫米，判据②）。 */
        const val DEPTH_MAX = 30f

        /** 槽深折算基准：30mm 时槽深项为 1（判据③）。 */
        const val DEPTH_BASE = 30f

        /** 间距项权重（判据③）。 */
        const val SPACING_WEIGHT = 0.6f

        /** 槽深项权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.4f

        /** 排水效率下限（判据③）。 */
        const val DRAINAGE_MIN = 0f

        /** 排水效率上限（判据③）。 */
        const val DRAINAGE_MAX = 1f

        /** 溢出闸门：槽深严格小于 5mm 才计入（判据④）。 */
        const val OVERFLOW_GATE = 5f
    }

    /** 当前滴水快照（不可变，外部只读）。 */
    var state: GuttaState = GuttaState(
        spec = GuttaSpec(dropSpacingMm = SPACING_MIN, channelDepthMm = DEPTH_MIN),
        drainage = 0f,
        overflowing = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfguttaStage = ShelfguttaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfguttaMark = ShelfguttaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfguttaStats = ShelfguttaStats.Empty
        private set

    /** 当前间距（已钳制）。 */
    private var spacing: Float = SPACING_MIN

    /** 当前槽深（已钳制）。 */
    private var depth: Float = DEPTH_MIN

    /** 是否已设间距（判据⑥ Empty 口径）。 */
    private var spacingKnown: Boolean = false

    /** 是否已设槽深；未设前溢出标记不按默认 2mm 误判（次维齐套守卫）。 */
    private var depthKnown: Boolean = false

    /** 当前溢出标记（快照回读）。 */
    private var overflowing: Boolean = false

    /** 当前排水效率（快照回读）。 */
    private var drainage: Float = 0f

    /** 上一条原始间距；用于判据⑤幂等比对。 */
    private var rawSpacing: Float? = null

    /** 上一条原始槽深；用于判据⑤幂等比对。 */
    private var rawDepth: Float? = null

    /** 降级置位：发生过 clamped / overflowing 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfguttaEvent): GuttaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfguttaEvent.SetSpacing -> onSetSpacing(event.v)
            is ShelfguttaEvent.SetDepth -> onSetDepth(event.v)
            ShelfguttaEvent.Reset -> onReset()
        }
    }

    private fun onSetSpacing(v: Float): GuttaState {
        if (stage == ShelfguttaStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("间距非有限值：$v")
            return state
        }
        spacingKnown = true

        // 判据⑤：连续同间距同槽深幂等，早退不改状态，避免重复累加溢出 / 钳制计数。
        val idempotent = rawSpacing != null && rawSpacing == v && rawDepth != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfguttaMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < SPACING_MIN || v > SPACING_MAX
        spacing = v.coerceIn(SPACING_MIN, SPACING_MAX)
        rawSpacing = v

        recomputeDrainage()
        // 判据④：槽深维未上报时不按默认 2mm 误判溢出；齐套后按 false→true 跃迁落账一次。
        val wasOverflowing = overflowing
        val overflowingNow = depthKnown && depth < OVERFLOW_GATE
        overflowing = overflowingNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfguttaMark.CLAMPED
            }
            overflowingNow -> {
                degraded = true
                if (!wasOverflowing) {
                    stats = stats.copy(overflowingCount = stats.overflowingCount + 1)
                }
                lastMark = ShelfguttaMark.OVERFLOWING
            }
            else -> lastMark = ShelfguttaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDepth(v: Float): GuttaState {
        if (stage == ShelfguttaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设间距时槽深上报被拒，快照保持 Empty。
        if (!spacingKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("槽深非有限值：$v")
            return state
        }

        // 判据⑤：连续同槽深同间距幂等，早退不改状态。
        val idempotent = rawSpacing != null && rawDepth != null && rawDepth == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfguttaMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < DEPTH_MIN || v > DEPTH_MAX
        depth = v.coerceIn(DEPTH_MIN, DEPTH_MAX)
        depthKnown = true
        rawDepth = v

        recomputeDrainage()
        val wasOverflowing = overflowing
        val overflowingNow = depth < OVERFLOW_GATE
        overflowing = overflowingNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfguttaMark.CLAMPED
            }
            overflowingNow -> {
                degraded = true
                if (!wasOverflowing) {
                    stats = stats.copy(overflowingCount = stats.overflowingCount + 1)
                }
                lastMark = ShelfguttaMark.OVERFLOWING
            }
            else -> lastMark = ShelfguttaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：排水效率 = min(1, (80 - 间距)/76×0.6 + 槽深/30×0.4)，再钳到 [0, 1]。 */
    private fun recomputeDrainage() {
        val spacingPart = (SPACING_MAX - spacing) / SPACING_BASE * SPACING_WEIGHT
        val depthPart = depth / DEPTH_BASE * DEPTH_WEIGHT
        val rawDrainage = spacingPart + depthPart
        drainage = min(DRAINAGE_MAX, rawDrainage.coerceIn(DRAINAGE_MIN, DRAINAGE_MAX))
    }

    private fun onReset(): GuttaState {
        spacing = SPACING_MIN
        depth = DEPTH_MIN
        spacingKnown = false
        depthKnown = false
        overflowing = false
        drainage = 0f
        rawSpacing = null
        rawDepth = null
        degraded = false
        stage = ShelfguttaStage.Empty
        reason = null
        lastMark = ShelfguttaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfguttaStage.Failed) {
            return
        }
        stage = when {
            !spacingKnown -> ShelfguttaStage.Empty
            degraded -> ShelfguttaStage.Degraded
            else -> ShelfguttaStage.Ready
        }
    }

    private fun reject(): GuttaState {
        lastMark = ShelfguttaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfguttaStage.Failed
        lastMark = ShelfguttaMark.INVALID
    }

    private fun publish(): GuttaState {
        state = GuttaState(
            spec = GuttaSpec(dropSpacingMm = spacing, channelDepthMm = depth),
            drainage = drainage,
            overflowing = overflowing,
        )
        return state
    }
}
