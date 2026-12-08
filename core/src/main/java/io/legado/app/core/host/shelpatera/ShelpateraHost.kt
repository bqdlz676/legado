package io.legado.app.core.host.shelpatera

import kotlin.math.min

/**
 * 书架盘饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，盘径钳制、
 * 浮雕锐度折算与积垢判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① dishDiameterMm 钳到 [20, 160]，越界计 clamped。
 * - ② intaglioDepthMm 钳到 [0, 12]，越界计 clamped。
 * - ③ relief = min(1, 盘径/160×0.5 + 刻深/12×0.5)，钳到 [0, 1]。
 * - ④ intaglioDepthMm > 9 时 grimed=true，计 grimed。
 * - ⑤ 同盘径同刻深幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / grimed）/ Empty（未设盘径）/ Failed。
 */
class ShelpateraHost {

    private companion object {
        /** 盘径下限（判据①）。 */
        const val DISH_MIN = 20f

        /** 盘径上限（判据①）。 */
        const val DISH_MAX = 160f

        /** 刻深下限（判据②）。 */
        const val DEPTH_MIN = 0f

        /** 刻深上限（判据②）。 */
        const val DEPTH_MAX = 12f

        /** 盘径折算分母：满浮雕锐度对应盘径 160mm（判据③）。 */
        const val DISH_BASE = 160f

        /** 刻深折算分母：满浮雕锐度对应刻深 12mm（判据③）。 */
        const val DEPTH_BASE = 12f

        /** 盘径权重（判据③）。 */
        const val DISH_WEIGHT = 0.5f

        /** 刻深权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.5f

        /** 浮雕锐度归一上限（判据③）。 */
        const val RELIEF_MAX = 1f

        /** 积垢阈值：刻深严格大于该值判积垢（判据④）。 */
        const val GRIME_THRESHOLD = 9f
    }

    /** 当前盘饰快照（不可变，外部只读）。 */
    var state: PateraState = PateraState(
        spec = PateraSpec(dishDiameterMm = 0f, intaglioDepthMm = 0f),
        relief = 0f,
        grimed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelpateraStage = ShelpateraStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelpateraMark = ShelpateraMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelpateraStats = ShelpateraStats.Empty
        private set

    /** 当前盘径（已钳制）。 */
    private var dishMm: Float = 0f

    /** 当前刻深（已钳制）。 */
    private var depthMm: Float = 0f

    /** 是否已设盘径（判据⑥ Empty 口径）。 */
    private var dishKnown: Boolean = false

    /** 当前积垢标记（快照回读）。 */
    private var grimed: Boolean = false

    /** 当前浮雕锐度（快照回读）。 */
    private var relief: Float = 0f

    /** 上一条原始盘径；用于判据⑤幂等比对。 */
    private var rawDish: Float? = null

    /** 上一条原始刻深；用于判据⑤幂等比对。 */
    private var rawDepth: Float? = null

    /** 降级置位：发生过 clamped / grimed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelpateraEvent): PateraState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelpateraEvent.SetDiameter -> onSetDiameter(event.d)
            is ShelpateraEvent.SetDepth -> onSetDepth(event.t)
            ShelpateraEvent.Reset -> onReset()
        }
    }

    private fun onSetDiameter(d: Float): PateraState {
        if (stage == ShelpateraStage.Failed) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("盘径非有限值：$d")
            return state
        }
        dishKnown = true

        // 判据⑤：连续同盘径同刻深幂等，早退不改状态，避免重复累加积垢 / 钳制计数。
        val idempotent = rawDish != null && rawDish == d && rawDepth != null && rawDepth == depthMm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelpateraMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < DISH_MIN || d > DISH_MAX
        dishMm = d.coerceIn(DISH_MIN, DISH_MAX)
        rawDish = d
        rawDepth = depthMm

        recomputeRelief()
        grimed = depthMm > GRIME_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelpateraMark.CLAMPED
            }
            else -> lastMark = ShelpateraMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDepth(t: Float): PateraState {
        if (stage == ShelpateraStage.Failed) {
            return reject()
        }
        // 判据⑥：未设盘径时刻深上报被拒，快照保持 Empty。
        if (!dishKnown) {
            return reject()
        }
        if (t.isNaN() || t.isInfinite()) {
            fail("刻深非有限值：$t")
            return state
        }

        // 判据⑤：连续同刻深同盘径幂等，早退不改状态。
        val idempotent = rawDish != null && rawDepth != null && rawDepth == t
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelpateraMark.IDEMPOTENT
            return publish()
        }

        val clamped = t < DEPTH_MIN || t > DEPTH_MAX
        depthMm = t.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = t

        recomputeRelief()
        grimed = depthMm > GRIME_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelpateraMark.CLAMPED
            }
            grimed -> {
                degraded = true
                stats = stats.copy(grimedCount = stats.grimedCount + 1)
                lastMark = ShelpateraMark.GRIMED
            }
            else -> lastMark = ShelpateraMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PateraState {
        dishMm = 0f
        depthMm = 0f
        dishKnown = false
        grimed = false
        relief = 0f
        rawDish = null
        rawDepth = null
        degraded = false
        stage = ShelpateraStage.Empty
        reason = null
        lastMark = ShelpateraMark.PLAIN
        return publish()
    }

    /** 判据③：浮雕锐度 = min(1, 盘径/160×0.5 + 刻深/12×0.5)，再钳到 [0, 1]。 */
    private fun recomputeRelief() {
        val dishRatio = dishMm / DISH_BASE
        val depthRatio = depthMm / DEPTH_BASE
        val raw = dishRatio * DISH_WEIGHT + depthRatio * DEPTH_WEIGHT
        relief = min(RELIEF_MAX, raw.coerceIn(0f, RELIEF_MAX))
    }

    private fun refreshStage() {
        if (stage == ShelpateraStage.Failed) {
            return
        }
        stage = when {
            !dishKnown -> ShelpateraStage.Empty
            degraded -> ShelpateraStage.Degraded
            else -> ShelpateraStage.Ready
        }
    }

    private fun reject(): PateraState {
        lastMark = ShelpateraMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelpateraStage.Failed
        lastMark = ShelpateraMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): PateraState {
        state = PateraState(
            spec = PateraSpec(dishDiameterMm = dishMm, intaglioDepthMm = depthMm),
            relief = relief,
            grimed = grimed,
        )
        return state
    }
}
