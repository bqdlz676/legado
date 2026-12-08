package io.legado.app.core.host.shelfapophyge

import io.legado.app.core.host.shelfapophyge.ApophygeSpec
import io.legado.app.core.host.shelfapophyge.ApophygeState
import io.legado.app.core.host.shelfapophyge.ShelfapophygeEvent
import io.legado.app.core.host.shelfapophyge.ShelfapophygeMark
import io.legado.app.core.host.shelfapophyge.ShelfapophygeStage
import io.legado.app.core.host.shelfapophyge.ShelfapophygeStats
import kotlin.math.min

/**
 * 柱脚起弧状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，半径 / 过渡比钳制、
 * 落柱缓冲折算与断弧判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖
 * 系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① radiusMm 钳到 [2, 50]，越界计 clamped。
 * - ② transitionRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ cushion = min(1, 半径/50×0.5 + 过渡比×0.5)，钳到 [0, 1]。
 * - ④ transitionRatio < 0.15 时 broken=true，计 broken；断弧判定需过渡宽齐套，且只在
 *   false→true 跃迁时落一次账，重复落定事件不重复累计。
 * - ⑤ 同半径同过渡幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / broken）/ Empty（未设半径）/ Failed。
 */
class ShelfapophygeHost {

    private companion object {
        /** 起弧半径下限（判据①）。 */
        const val RADIUS_MIN = 2f

        /** 起弧半径上限（判据①）。 */
        const val RADIUS_MAX = 50f

        /** 半径项权重（判据③）。 */
        const val RADIUS_WEIGHT = 0.5f

        /** 过渡比下限（判据②）。 */
        const val TRANSITION_MIN = 0f

        /** 过渡比上限（判据②）。 */
        const val TRANSITION_MAX = 1f

        /** 过渡项权重（判据③）。 */
        const val TRANSITION_WEIGHT = 0.5f

        /** 缓冲归一下限（判据③）。 */
        const val CUSHION_MIN = 0f

        /** 缓冲归一上限（判据③）。 */
        const val CUSHION_MAX = 1f

        /** 断弧闸门：过渡比严格小于 0.15 才判断弧（判据④）。 */
        const val BROKEN_GATE = 0.15f
    }

    /** 当前柱脚快照（不可变，外部只读）。 */
    var state: ApophygeState = ApophygeState(
        spec = ApophygeSpec(radiusMm = RADIUS_MIN, transitionRatio = TRANSITION_MIN),
        cushion = 0f,
        broken = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfapophygeStage = ShelfapophygeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfapophygeMark = ShelfapophygeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfapophygeStats = ShelfapophygeStats.Empty
        private set

    /** 当前起弧半径（已钳制）。 */
    private var radius: Float = RADIUS_MIN

    /** 当前收分过渡比（已钳制）。 */
    private var transition: Float = TRANSITION_MIN

    /** 是否已设半径（判据⑥ Empty 口径）。 */
    private var radiusKnown: Boolean = false

    /** 是否已设过渡比；未设前不触发断弧标记，避免空数据误报。 */
    private var transitionKnown: Boolean = false

    /** 当前断弧标记（快照回读）。 */
    private var broken: Boolean = false

    /** 当前落柱缓冲（快照回读）。 */
    private var cushion: Float = 0f

    /** 上一条原始半径；用于判据⑤幂等比对。 */
    private var rawRadius: Float? = null

    /** 上一条原始过渡比；用于判据⑤幂等比对。 */
    private var rawTransition: Float? = null

    /** 降级置位：发生过 clamped / broken 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfapophygeEvent): ApophygeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfapophygeEvent.SetRadius -> onSetRadius(event.v)
            is ShelfapophygeEvent.SetTransition -> onSetTransition(event.v)
            ShelfapophygeEvent.Reset -> onReset()
        }
    }

    private fun onSetRadius(v: Float): ApophygeState {
        if (stage == ShelfapophygeStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("起弧半径非有限值：$v")
            return state
        }
        radiusKnown = true

        // 判据⑤：连续同半径同过渡幂等，早退不改状态，避免重复累加断弧 / 钳制计数。
        val idempotent = rawRadius != null && rawRadius == v &&
            rawTransition != null && rawTransition == transition
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfapophygeMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < RADIUS_MIN || v > RADIUS_MAX
        radius = v.coerceIn(RADIUS_MIN, RADIUS_MAX)
        rawRadius = v
        rawTransition = transition

        recomputeCushion()
        // 断弧由过渡比闸门判定；过渡比未上报时不据默认零值判断弧，半径事件只回读快照标记。
        val wasBroken = broken
        val brokenNow = transitionKnown && transition < BROKEN_GATE
        broken = brokenNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfapophygeMark.CLAMPED
            }
            brokenNow -> {
                degraded = true
                if (!wasBroken) {
                    stats = stats.copy(brokenCount = stats.brokenCount + 1)
                }
                lastMark = ShelfapophygeMark.BROKEN
            }
            else -> lastMark = ShelfapophygeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTransition(v: Float): ApophygeState {
        if (stage == ShelfapophygeStage.Failed) {
            return reject()
        }
        // 判据⑥：未设半径时过渡比上报被拒，快照保持 Empty。
        if (!radiusKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("过渡比非有限值：$v")
            return state
        }
        transitionKnown = true

        // 判据⑤：连续同过渡同半径幂等，早退不改状态。
        val idempotent = rawRadius != null && rawTransition != null && rawTransition == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfapophygeMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < TRANSITION_MIN || v > TRANSITION_MAX
        transition = v.coerceIn(TRANSITION_MIN, TRANSITION_MAX)
        rawTransition = v

        recomputeCushion()
        val wasBroken = broken
        val brokenNow = transition < BROKEN_GATE
        broken = brokenNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfapophygeMark.CLAMPED
        } else if (brokenNow) {
            degraded = true
            if (!wasBroken) {
                stats = stats.copy(brokenCount = stats.brokenCount + 1)
            }
            lastMark = ShelfapophygeMark.BROKEN
        } else {
            lastMark = ShelfapophygeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：缓冲 = min(1, 半径/50×0.5 + 过渡比×0.5)，再钳到 [0, 1]。 */
    private fun recomputeCushion() {
        val radiusPart = radius / RADIUS_MAX * RADIUS_WEIGHT
        val transitionPart = transition * TRANSITION_WEIGHT
        val rawCushion = radiusPart + transitionPart
        cushion = min(CUSHION_MAX, rawCushion.coerceIn(CUSHION_MIN, CUSHION_MAX))
    }

    private fun onReset(): ApophygeState {
        radius = RADIUS_MIN
        transition = TRANSITION_MIN
        radiusKnown = false
        transitionKnown = false
        broken = false
        cushion = 0f
        rawRadius = null
        rawTransition = null
        degraded = false
        stage = ShelfapophygeStage.Empty
        reason = null
        lastMark = ShelfapophygeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfapophygeStage.Failed) {
            return
        }
        stage = when {
            !radiusKnown -> ShelfapophygeStage.Empty
            degraded -> ShelfapophygeStage.Degraded
            else -> ShelfapophygeStage.Ready
        }
    }

    private fun reject(): ApophygeState {
        lastMark = ShelfapophygeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfapophygeStage.Failed
        lastMark = ShelfapophygeMark.INVALID
    }

    private fun publish(): ApophygeState {
        state = ApophygeState(
            spec = ApophygeSpec(radiusMm = radius, transitionRatio = transition),
            cushion = cushion,
            broken = broken,
        )
        return state
    }
}
