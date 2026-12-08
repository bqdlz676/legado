package io.legado.app.core.host.readingloft

import io.legado.app.core.host.readingloft.LoftSpec
import io.legado.app.core.host.readingloft.LoftState
import io.legado.app.core.host.readingloft.ReadingloftEvent
import io.legado.app.core.host.readingloft.ReadingloftMark
import io.legado.app.core.host.readingloft.ReadingloftStage
import io.legado.app.core.host.readingloft.ReadingloftStats
import kotlin.math.min

/**
 * 阅读阁楼状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，净高 / 斜顶角钳制、
 * 余量折算与碰头判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① clearHeightMm 钳到 [1200, 2600]，越界计 clamped。
 * - ② slopeDeg 钳到 [0, 60]，越界计 clamped。
 * - ③ headroom = min(1, (clearHeightMm-1200)/1400 × 0.7 + (1 − slopeDeg/60) × 0.3)，钳到 [0, 1]。
 * - ④ headroom < 0.25 时 knocksHead=true，计 knocksHead。
 * - ⑤ 同高同角幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / knocksHead）/ Empty（未设净高）/ Failed。
 */
class ReadingloftHost {

    private companion object {
        /** 净高下限（判据①）。 */
        const val HEIGHT_MIN = 1200f

        /** 净高上限（判据①）。 */
        const val HEIGHT_MAX = 2600f

        /** 净高跨档跨度：2600 − 1200 = 1400（判据③）。 */
        const val HEIGHT_SPAN = 1400f

        /** 斜顶角下限（判据②）。 */
        const val SLOPE_MIN = 0f

        /** 斜顶角上限（判据②）。 */
        const val SLOPE_MAX = 60f

        /** 净高项权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.7f

        /** 斜顶角项权重（判据③）。 */
        const val SLOPE_WEIGHT = 0.3f

        /** 余量下限（判据③）。 */
        const val HEADROOM_MIN = 0f

        /** 余量上限（判据③）。 */
        const val HEADROOM_MAX = 1f

        /** 碰头闸门：余量严格小于 0.25 才碰头（判据④）。 */
        const val KNOCK_GATE = 0.25f
    }

    /** 当前阁楼快照（不可变，外部只读）。 */
    var state: LoftState = LoftState(
        spec = LoftSpec(clearHeightMm = 0f, slopeDeg = 0f),
        headroom = 0f,
        knocksHead = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingloftStage = ReadingloftStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingloftMark = ReadingloftMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingloftStats = ReadingloftStats.Empty
        private set

    /** 当前净高（已钳制）。 */
    private var heightMm: Float = 0f

    /** 当前斜顶角（已钳制）。 */
    private var slopeDeg: Float = 0f

    /** 是否已设净高（判据⑥ Empty 口径）。 */
    private var heightKnown: Boolean = false

    /** 当前碰头标记（快照回读）。 */
    private var knocksHead: Boolean = false

    /** 当前起身余量（快照回读）。 */
    private var headroom: Float = 0f

    /** 上一条原始净高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 上一条原始斜顶角；用于判据⑤幂等比对。 */
    private var rawSlope: Float? = null

    /** 降级置位：发生过 clamped / knocksHead 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingloftEvent): LoftState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingloftEvent.SetClearHeight -> onSetHeight(event.h)
            is ReadingloftEvent.SetSlope -> onSetSlope(event.s)
            ReadingloftEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(h: Float): LoftState {
        if (stage == ReadingloftStage.Failed) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("净高非有限值：$h")
            return state
        }
        heightKnown = true

        // 判据⑤：连续同高同角幂等，早退不改状态，避免重复累加碰头 / 钳制计数。
        val idempotent = rawHeight != null && rawHeight == h && rawSlope != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingloftMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        heightMm = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = h

        recomputeHeadroom()
        knocksHead = settleKnock()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingloftMark.CLAMPED
            }
            knocksHead -> lastMark = ReadingloftMark.KNOCKS_HEAD
            else -> lastMark = ReadingloftMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSlope(s: Float): LoftState {
        if (stage == ReadingloftStage.Failed) {
            return reject()
        }
        // 判据⑥：未设净高时斜顶角上报被拒，快照保持 Empty。
        if (!heightKnown) {
            return reject()
        }
        if (s.isNaN() || s.isInfinite()) {
            fail("斜顶角非有限值：$s")
            return state
        }

        // 判据⑤：连续同角同高幂等，早退不改状态。
        val idempotent = rawHeight != null && rawSlope != null && rawSlope == s
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingloftMark.IDEMPOTENT
            return publish()
        }

        val clamped = s < SLOPE_MIN || s > SLOPE_MAX
        slopeDeg = s.coerceIn(SLOPE_MIN, SLOPE_MAX)
        rawSlope = s

        recomputeHeadroom()
        knocksHead = settleKnock()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingloftMark.CLAMPED
            }
            knocksHead -> lastMark = ReadingloftMark.KNOCKS_HEAD
            else -> lastMark = ReadingloftMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): LoftState {
        heightMm = 0f
        slopeDeg = 0f
        heightKnown = false
        knocksHead = false
        headroom = 0f
        rawHeight = null
        rawSlope = null
        degraded = false
        stage = ReadingloftStage.Empty
        reason = null
        lastMark = ReadingloftMark.PLAIN
        return publish()
    }

    /** 判据③：净高项 ×0.7 + 顶角项 ×0.3，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeHeadroom() {
        val heightPart = (heightMm - HEIGHT_MIN) / HEIGHT_SPAN * HEIGHT_WEIGHT
        val slopePart = (1f - slopeDeg / SLOPE_MAX) * SLOPE_WEIGHT
        val rawHeadroom = heightPart + slopePart
        headroom = min(HEADROOM_MAX, rawHeadroom.coerceIn(HEADROOM_MIN, HEADROOM_MAX))
    }

    /** 碰头为净高/斜角合取状态，边沿触发：仅 false→true 跃迁计一次，两入口共用；同一条记录多次合法提交最多 +1。 */
    private fun settleKnock(): Boolean {
        val next = headroom < KNOCK_GATE
        if (next && !state.knocksHead) {
            degraded = true
            stats = stats.copy(knocksHeadCount = stats.knocksHeadCount + 1)
        }
        return next
    }

    private fun refreshStage() {
        if (stage == ReadingloftStage.Failed) {
            return
        }
        stage = when {
            !heightKnown -> ReadingloftStage.Empty
            degraded -> ReadingloftStage.Degraded
            else -> ReadingloftStage.Ready
        }
    }

    private fun reject(): LoftState {
        lastMark = ReadingloftMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingloftStage.Failed
        lastMark = ReadingloftMark.INVALID
    }

    private fun publish(): LoftState {
        state = LoftState(
            spec = LoftSpec(clearHeightMm = heightMm, slopeDeg = slopeDeg),
            headroom = headroom,
            knocksHead = knocksHead,
        )
        return state
    }
}
