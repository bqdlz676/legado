package io.legado.app.core.host.inkviridian

import io.legado.app.core.host.inkviridian.InkviridianEvent
import io.legado.app.core.host.inkviridian.InkviridianMark
import io.legado.app.core.host.inkviridian.InkviridianStage
import io.legado.app.core.host.inkviridian.InkviridianStats
import io.legado.app.core.host.inkviridian.ViridianSpec
import io.legado.app.core.host.inkviridian.ViridianState
import kotlin.math.min

/**
 * 铬绿墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，氧化铬比例与时长钳制、
 * 冷翠沉着折算与发黑判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① chromeOxideRatio 钳到 [0, 1]，越界计 clamped。
 * - ② grindMinutes 钳到 [0, 150]，越界计 clamped。
 * - ③ depth = min(1, 比例×0.7 + 时长/150×0.3)，钳到 [0, 1]。
 * - ④ grindMinutes > 120 时 blackened = true，计 blackened。
 * - ⑤ 同比例同时长重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / blackened）/ Empty（未设氧化铬）/ Failed。
 */
class InkviridianHost {

    private companion object {
        /** 氧化铬比例下限（判据①）。 */
        const val RATIO_MIN = 0f

        /** 氧化铬比例上限（判据①）。 */
        const val RATIO_MAX = 1f

        /** 研磨时长下限（分钟，判据②）。 */
        const val MINUTES_MIN = 0

        /** 研磨时长上限（分钟，判据②）。 */
        const val MINUTES_MAX = 150

        /** 氧化铬项权重（判据③）。 */
        const val RATIO_WEIGHT = 0.7f

        /** 时长折算分母：满沉着对应 150 分钟（判据③）。 */
        const val MINUTES_BASE = 150f

        /** 时长项权重（判据③）。 */
        const val MINUTES_WEIGHT = 0.3f

        /** 沉着度归一上限（判据③）。 */
        const val DEPTH_MAX = 1f

        /** 发黑闸门：严格大于才发黑（判据④）。 */
        const val BLACKEN_GATE = 120
    }

    /** 当前铬绿墨快照（不可变，外部只读）。 */
    var state: ViridianState = ViridianState(
        spec = ViridianSpec(chromeOxideRatio = RATIO_MIN, grindMinutes = MINUTES_MIN),
        depth = 0f,
        blackened = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkviridianStage = InkviridianStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkviridianMark = InkviridianMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkviridianStats = InkviridianStats.Empty
        private set

    /** 当前氧化铬比例（已钳制）。 */
    private var ratio: Float = RATIO_MIN

    /** 当前研磨时长（已钳制）。 */
    private var minutes: Int = MINUTES_MIN

    /** 是否已设氧化铬（判据⑥ Empty 口径）。 */
    private var ratioKnown: Boolean = false

    /** 当前发黑标记（快照回读）。 */
    private var blackened: Boolean = false

    /** 当前冷翠沉着度（快照回读）。 */
    private var depth: Float = 0f

    /** 上一条原始比例；用于判据⑤幂等比对。 */
    private var rawRatio: Float? = null

    /** 上一条原始时长；用于判据⑤幂等比对。 */
    private var rawMinutes: Int? = null

    /** 降级置位：发生过 clamped / blackened 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkviridianEvent): ViridianState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkviridianEvent.SetOxide -> onSetOxide(event.v)
            is InkviridianEvent.SetMinutes -> onSetMinutes(event.m)
            InkviridianEvent.Reset -> onReset()
        }
    }

    private fun onSetOxide(v: Float): ViridianState {
        if (stage == InkviridianStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("氧化铬比例非有限值：$v")
            return state
        }

        // 判据⑤：连续同比例同时长幂等，早退不改状态，避免重复累加钳制 / 发黑计数。
        val idempotent = rawRatio != null && rawMinutes != null && rawRatio == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkviridianMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < RATIO_MIN || v > RATIO_MAX
        ratio = v.coerceIn(RATIO_MIN, RATIO_MAX)
        rawRatio = v
        ratioKnown = true

        recomputeDepth()
        blackened = isBlackened()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkviridianMark.CLAMPED
            }
            blackened -> {
                // 发黑归属时长维度：比例事件只回读标记，不重复累计 blackenedCount。
                degraded = true
                lastMark = InkviridianMark.BLACKENED
            }
            else -> lastMark = InkviridianMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMinutes(m: Int): ViridianState {
        if (stage == InkviridianStage.Failed) {
            return reject()
        }
        // 判据⑥：未设氧化铬时研磨时长上报被拒，快照保持 Empty。
        if (!ratioKnown) {
            return reject()
        }

        val idempotent = rawRatio != null && rawMinutes != null && rawMinutes == m
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkviridianMark.IDEMPOTENT
            return publish()
        }

        val clamped = m < MINUTES_MIN || m > MINUTES_MAX
        minutes = m.coerceIn(MINUTES_MIN, MINUTES_MAX)
        rawMinutes = m

        recomputeDepth()
        blackened = isBlackened()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkviridianMark.CLAMPED
            }
            blackened -> {
                degraded = true
                stats = stats.copy(blackenedCount = stats.blackenedCount + 1)
                lastMark = InkviridianMark.BLACKENED
            }
            else -> lastMark = InkviridianMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：比例项 ×0.7 + 时长项 ×0.3，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeDepth() {
        val ratioTerm = ratio * RATIO_WEIGHT
        val minuteTerm = minutes.toFloat() / MINUTES_BASE * MINUTES_WEIGHT
        depth = min(DEPTH_MAX, (ratioTerm + minuteTerm).coerceIn(0f, DEPTH_MAX))
    }

    /** 判据④：研磨时长严格大于 120 分钟判发黑。 */
    private fun isBlackened(): Boolean {
        return minutes > BLACKEN_GATE
    }

    private fun onReset(): ViridianState {
        ratio = RATIO_MIN
        minutes = MINUTES_MIN
        ratioKnown = false
        blackened = false
        depth = 0f
        rawRatio = null
        rawMinutes = null
        degraded = false
        stage = InkviridianStage.Empty
        reason = null
        lastMark = InkviridianMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkviridianStage.Failed) {
            return
        }
        stage = when {
            !ratioKnown -> InkviridianStage.Empty
            degraded -> InkviridianStage.Degraded
            else -> InkviridianStage.Ready
        }
    }

    private fun reject(): ViridianState {
        lastMark = InkviridianMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkviridianStage.Failed
        lastMark = InkviridianMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): ViridianState {
        state = ViridianState(
            spec = ViridianSpec(chromeOxideRatio = ratio, grindMinutes = minutes),
            depth = depth,
            blackened = blackened,
        )
        return state
    }
}
