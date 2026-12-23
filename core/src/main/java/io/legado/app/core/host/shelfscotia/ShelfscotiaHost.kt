package io.legado.app.core.host.shelfscotia

import io.legado.app.core.host.shelfscotia.ScotiaSpec
import io.legado.app.core.host.shelfscotia.ScotiaState
import io.legado.app.core.host.shelfscotia.ShelfscotiaEvent
import io.legado.app.core.host.shelfscotia.ShelfscotiaMark
import io.legado.app.core.host.shelfscotia.ShelfscotiaStage
import io.legado.app.core.host.shelfscotia.ShelfscotiaStats
import kotlin.math.min

/**
 * 凹圆线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，槽深 / 半径钳制、
 * 阴影凹陷折算与积水判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① grooveDepthMm 钳到 [2, 40]，越界计 clamped。
 * - ② curvatureRadiusMm 钳到 [5, 90]，越界计 clamped。
 * - ③ shadow = min(1, 槽深/40×0.6 + (90 − 半径)/85×0.4)，钳到 [0, 1]。
 * - ④ 槽深 > 曲率半径时 pooled=true，计 pooled。
 * - ⑤ 同深同径幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / pooled）/ Empty（未设槽深）/ Failed。
 */
class ShelfscotiaHost {

    private companion object {
        /** 槽深下限（毫米，判据①）。 */
        const val DEPTH_MIN = 2f

        /** 槽深上限（毫米，判据①）。 */
        const val DEPTH_MAX = 40f

        /** 曲率半径下限（毫米，判据②）。 */
        const val RADIUS_MIN = 5f

        /** 曲率半径上限（毫米，判据②）。 */
        const val RADIUS_MAX = 90f

        /** 槽深满档基准：40mm 时深项为 1（判据③）。 */
        const val DEPTH_BASE = 40f

        /** 半径满档基准：90mm 时半径项为 0（判据③）。 */
        const val RADIUS_TOP = 90f

        /** 半径跨度：90 − 5 = 85mm（判据③）。 */
        const val RADIUS_SPAN = 85f

        /** 深项权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.6f

        /** 径项权重（判据③）。 */
        const val RADIUS_WEIGHT = 0.4f

        /** 阴影下限（判据③）。 */
        const val SHADOW_MIN = 0f

        /** 阴影上限（判据③）。 */
        const val SHADOW_MAX = 1f
    }

    /** 当前线脚快照（不可变，外部只读）。 */
    var state: ScotiaState = ScotiaState(
        spec = ScotiaSpec(grooveDepthMm = DEPTH_MIN, curvatureRadiusMm = RADIUS_MAX),
        shadow = 0f,
        pooled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfscotiaStage = ShelfscotiaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfscotiaMark = ShelfscotiaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfscotiaStats = ShelfscotiaStats.Empty
        private set

    /** 当前槽深（已钳制）。 */
    private var depth: Float = DEPTH_MIN

    /** 当前曲率半径（已钳制）。 */
    private var radius: Float = RADIUS_MAX

    /** 是否已设槽深（判据⑥ Empty 口径）。 */
    private var depthKnown: Boolean = false

    /** 是否已设半径；半径未上报前不触发积水判定，避免空数据误报。 */
    private var radiusKnown: Boolean = false

    /** 当前积水标记（快照回读）。 */
    private var pooled: Boolean = false

    /** 当前阴影凹陷（快照回读）。 */
    private var shadow: Float = 0f

    /** 上一条原始槽深；用于判据⑤幂等比对。 */
    private var rawDepth: Float? = null

    /** 上一条原始半径；用于判据⑤幂等比对。 */
    private var rawRadius: Float? = null

    /** 降级置位：发生过 clamped / pooled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfscotiaEvent): ScotiaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfscotiaEvent.SetDepth -> onSetDepth(event.v)
            is ShelfscotiaEvent.SetRadius -> onSetRadius(event.v)
            ShelfscotiaEvent.Reset -> onReset()
        }
    }

    private fun onSetDepth(v: Float): ScotiaState {
        if (stage == ShelfscotiaStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("槽深非有限值：$v")
            return state
        }
        depthKnown = true

        // 判据⑤：连续同深同径幂等，早退不改状态，避免重复累加积水 / 钳制计数。
        val idempotent = rawDepth != null && rawDepth == v && rawRadius != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfscotiaMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < DEPTH_MIN || v > DEPTH_MAX
        depth = v.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = v

        recomputeShadow()
        refreshPooled()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfscotiaMark.CLAMPED
            }
            pooled -> {
                degraded = true
                stats = stats.copy(pooledCount = stats.pooledCount + 1)
                lastMark = ShelfscotiaMark.POOLED
            }
            else -> lastMark = ShelfscotiaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetRadius(v: Float): ScotiaState {
        if (stage == ShelfscotiaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设槽深时半径上报被拒，快照保持 Empty。
        if (!depthKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("曲率半径非有限值：$v")
            return state
        }
        radiusKnown = true

        // 判据⑤：连续同径同深幂等，早退不改状态。
        val idempotent = rawDepth != null && rawRadius != null && rawRadius == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfscotiaMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < RADIUS_MIN || v > RADIUS_MAX
        radius = v.coerceIn(RADIUS_MIN, RADIUS_MAX)
        rawRadius = v

        recomputeShadow()
        refreshPooled()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfscotiaMark.CLAMPED
            }
            pooled -> {
                degraded = true
                stats = stats.copy(pooledCount = stats.pooledCount + 1)
                lastMark = ShelfscotiaMark.POOLED
            }
            else -> lastMark = ShelfscotiaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：阴影 = min(1, 槽深/40×0.6 + (90 − 半径)/85×0.4)，再钳到 [0, 1]。 */
    private fun recomputeShadow() {
        val depthPart = depth / DEPTH_BASE * DEPTH_WEIGHT
        val radiusPart = (RADIUS_TOP - radius) / RADIUS_SPAN * RADIUS_WEIGHT
        val rawShadow = depthPart + radiusPart
        shadow = min(SHADOW_MAX, rawShadow.coerceIn(SHADOW_MIN, SHADOW_MAX))
    }

    /** 判据④：槽深 > 半径判积水；半径未上报前不判，标记只在此回读，计数由 when 分支落账。 */
    private fun refreshPooled() {
        pooled = radiusKnown && depth > radius
    }

    private fun onReset(): ScotiaState {
        depth = DEPTH_MIN
        radius = RADIUS_MAX
        depthKnown = false
        radiusKnown = false
        pooled = false
        shadow = 0f
        rawDepth = null
        rawRadius = null
        degraded = false
        stage = ShelfscotiaStage.Empty
        reason = null
        lastMark = ShelfscotiaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfscotiaStage.Failed) {
            return
        }
        stage = when {
            !depthKnown -> ShelfscotiaStage.Empty
            degraded -> ShelfscotiaStage.Degraded
            else -> ShelfscotiaStage.Ready
        }
    }

    private fun reject(): ScotiaState {
        lastMark = ShelfscotiaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfscotiaStage.Failed
        lastMark = ShelfscotiaMark.INVALID
    }

    private fun publish(): ScotiaState {
        state = ScotiaState(
            spec = ScotiaSpec(grooveDepthMm = depth, curvatureRadiusMm = radius),
            shadow = shadow,
            pooled = pooled,
        )
        return state
    }
}
