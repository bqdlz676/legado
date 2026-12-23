package io.legado.app.core.host.shelfastragal

import kotlin.math.min

/**
 * 书架半圆线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，半径钳制、
 * 圆润节奏折算与磨圆判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① mouldRadiusMm 钳到 [1, 20]，越界计 clamped。
 * - ② grooveCount 钳到 [0, 6]，越界计 clamped。
 * - ③ roundness = min(1, 半径/20×0.6 + 凹槽/6×0.4)，钳到 [0, 1]。
 * - ④ mouldRadiusMm < 3 时 blunted=true，计 blunted。
 * - ⑤ 同半径同凹槽幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / blunted）/ Empty（未设半径）/ Failed。
 */
class ShelfastragalHost {

    private companion object {
        /** 半径下限（判据①）。 */
        const val RADIUS_MIN = 1f

        /** 半径上限（判据①）。 */
        const val RADIUS_MAX = 20f

        /** 半径折算基准：满圆润对应半径 20mm（判据③）。 */
        const val RADIUS_BASE = 20f

        /** 凹槽数下限（判据②）。 */
        const val GROOVE_MIN = 0

        /** 凹槽数上限（判据②）。 */
        const val GROOVE_MAX = 6

        /** 凹槽折算基准：满圆润对应凹槽 6（判据③）。 */
        const val GROOVE_BASE = 6f

        /** 半径项权重（判据③）。 */
        const val RADIUS_WEIGHT = 0.6f

        /** 凹槽项权重（判据③）。 */
        const val GROOVE_WEIGHT = 0.4f

        /** 圆润归一上限（判据③）。 */
        const val ROUNDNESS_MAX = 1f

        /** 磨圆闸门：半径严格小于 3mm 判断圆（判据④）。 */
        const val BLUNT_GATE = 3f
    }

    /** 当前线脚快照（不可变，外部只读）。 */
    var state: AstragalState = AstragalState(
        spec = AstragalSpec(mouldRadiusMm = 0f, grooveCount = 0),
        roundness = 0f,
        blunted = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfastragalStage = ShelfastragalStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfastragalMark = ShelfastragalMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfastragalStats = ShelfastragalStats.Empty
        private set

    /** 当前半径（已钳制）。 */
    private var radius: Float = 0f

    /** 当前凹槽数（已钳制）。 */
    private var grooves: Int = 0

    /** 是否已设半径（判据⑥ Empty 口径）。 */
    private var radiusKnown: Boolean = false

    /** 是否已设凹槽；未设前不触发磨圆标记，避免空数据误报。 */
    private var grooveKnown: Boolean = false

    /** 当前磨圆标记（快照回读）。 */
    private var blunted: Boolean = false

    /** 当前圆润节奏（快照回读）。 */
    private var roundness: Float = 0f

    /** 上一条原始半径；用于判据⑤幂等比对。 */
    private var rawRadius: Float? = null

    /** 上一条原始凹槽；用于判据⑤幂等比对。 */
    private var rawGrooves: Int? = null

    /** 降级置位：发生过 clamped / blunted 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfastragalEvent): AstragalState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfastragalEvent.SetRadius -> onSetRadius(event.r)
            is ShelfastragalEvent.SetGrooves -> onSetGrooves(event.n)
            ShelfastragalEvent.Reset -> onReset()
        }
    }

    private fun onSetRadius(r: Float): AstragalState {
        if (stage == ShelfastragalStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("半径非有限值：$r")
            return state
        }
        radiusKnown = true

        // 判据⑤：连续同半径同凹槽幂等，早退不改状态，避免重复累加磨圆 / 钳制计数。
        val idempotent = rawRadius != null && rawRadius == r && rawGrooves != null && rawGrooves == grooves
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfastragalMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < RADIUS_MIN || r > RADIUS_MAX
        radius = r.coerceIn(RADIUS_MIN, RADIUS_MAX)
        rawRadius = r
        rawGrooves = grooves

        recomputeRoundness()
        blunted = radius < BLUNT_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfastragalMark.CLAMPED
            }
            blunted -> {
                degraded = true
                stats = stats.copy(bluntedCount = stats.bluntedCount + 1)
                lastMark = ShelfastragalMark.BLUNTED
            }
            else -> lastMark = ShelfastragalMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGrooves(n: Int): AstragalState {
        if (stage == ShelfastragalStage.Failed) {
            return reject()
        }
        // 判据⑥：未设半径时凹槽上报被拒，快照保持 Empty。
        if (!radiusKnown) {
            return reject()
        }
        grooveKnown = true

        // 判据⑤：连续同凹槽同半径幂等，早退不改状态。
        val idempotent = rawRadius != null && rawGrooves != null && rawGrooves == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfastragalMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < GROOVE_MIN || n > GROOVE_MAX
        grooves = n.coerceIn(GROOVE_MIN, GROOVE_MAX)
        rawGrooves = n

        recomputeRoundness()
        // 磨圆由半径闸门判定：凹槽事件只回读快照标记，不重复累计磨圆计数，避免同态双计。
        blunted = radius < BLUNT_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfastragalMark.CLAMPED
        } else {
            lastMark = ShelfastragalMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：圆润 = min(1, 半径/20×0.6 + 凹槽/6×0.4)，再钳到 [0, 1]。 */
    private fun recomputeRoundness() {
        val radiusPart = radius / RADIUS_BASE * RADIUS_WEIGHT
        val groovePart = grooves.toFloat() / GROOVE_BASE * GROOVE_WEIGHT
        val rawRoundness = radiusPart + groovePart
        roundness = min(ROUNDNESS_MAX, rawRoundness.coerceIn(0f, ROUNDNESS_MAX))
    }

    private fun onReset(): AstragalState {
        radius = 0f
        grooves = 0
        radiusKnown = false
        grooveKnown = false
        blunted = false
        roundness = 0f
        rawRadius = null
        rawGrooves = null
        degraded = false
        stage = ShelfastragalStage.Empty
        reason = null
        lastMark = ShelfastragalMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfastragalStage.Failed) {
            return
        }
        stage = when {
            !radiusKnown -> ShelfastragalStage.Empty
            degraded -> ShelfastragalStage.Degraded
            else -> ShelfastragalStage.Ready
        }
    }

    private fun reject(): AstragalState {
        lastMark = ShelfastragalMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfastragalStage.Failed
        lastMark = ShelfastragalMark.INVALID
    }

    private fun publish(): AstragalState {
        state = AstragalState(
            spec = AstragalSpec(mouldRadiusMm = radius, grooveCount = grooves),
            roundness = roundness,
            blunted = blunted,
        )
        return state
    }
}
