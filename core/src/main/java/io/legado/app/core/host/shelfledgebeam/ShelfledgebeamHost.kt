package io.legado.app.core.host.shelfledgebeam

import io.legado.app.core.host.shelfledgebeam.LedgeBeamSpec
import io.legado.app.core.host.shelfledgebeam.LedgeBeamState
import io.legado.app.core.host.shelfledgebeam.ShelfledgebeamEvent
import io.legado.app.core.host.shelfledgebeam.ShelfledgebeamMark
import io.legado.app.core.host.shelfledgebeam.ShelfledgebeamStage
import io.legado.app.core.host.shelfledgebeam.ShelfledgebeamStats
import kotlin.math.min

/**
 * 书架搁梁状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，挠度指数与加撑
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① beamDepthMm 钳到 [12, 60]，越界计 clamped。
 * - ② spanMm 钳到 [300, 1800]，越界计 clamped。
 * - ③ deflection = min(1, spanMm/1800 × 0.6 + (1 − beamDepthMm/60) × 0.4)，钳到 [0, 1]。
 * - ④ deflection > 0.5 时 needsProp=true，计 needsProp。
 * - ⑤ 同 depth+span 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / needsProp）/ Empty（未设梁厚）/ Failed。
 */
class ShelfledgebeamHost {

    private companion object {
        /** 梁厚下限（判据①）。 */
        const val DEPTH_MIN = 12f

        /** 梁厚上限（判据①）。 */
        const val DEPTH_MAX = 60f

        /** 跨距下限（判据②）。 */
        const val SPAN_MIN = 300f

        /** 跨距上限（判据②）。 */
        const val SPAN_MAX = 1800f

        /** 挠度归一上限（判据③）。 */
        const val DEFLECTION_MAX = 1f

        /** 加撑挠度阈值（判据④）。 */
        const val PROP_THRESHOLD = 0.5f
    }

    /** 当前搁梁快照（不可变，外部只读）。 */
    var state: LedgeBeamState = LedgeBeamState(
        spec = LedgeBeamSpec(beamDepthMm = DEPTH_MIN, spanMm = SPAN_MIN),
        deflection = 0f,
        needsProp = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfledgebeamStage = ShelfledgebeamStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfledgebeamMark = ShelfledgebeamMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfledgebeamStats = ShelfledgebeamStats.Empty
        private set

    /** 梁厚是否已设置；未设置落 Empty（判据⑥）。 */
    private var depthSet: Boolean = false

    /** 当前梁厚（钳制后）。 */
    private var depth: Float = DEPTH_MIN

    /** 当前跨距（钳制后）。 */
    private var span: Float = SPAN_MIN

    /** 上一条原始梁厚；用于判据⑤幂等比对。 */
    private var lastRawDepth: Float? = null

    /** 上一条原始跨距；用于判据⑤幂等比对。 */
    private var lastRawSpan: Float? = null

    /** 降级置位：发生过 clamped / needsProp 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 上一帧加撑状态：用于 false→true 边沿触发，避免同一条记录被两个 setter 重复计次。 */
    private var wasNeedsProp: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfledgebeamEvent): LedgeBeamState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfledgebeamEvent.SetDepth -> onSetDepth(event.d)
            is ShelfledgebeamEvent.SetSpan -> onSetSpan(event.s)
            ShelfledgebeamEvent.Reset -> onReset()
        }
    }

    private fun onSetDepth(d: Float): LedgeBeamState {
        if (stage == ShelfledgebeamStage.Failed) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("梁厚非有限值：$d")
            return state
        }

        val clamped = d < DEPTH_MIN || d > DEPTH_MAX
        depth = d.coerceIn(DEPTH_MIN, DEPTH_MAX)
        depthSet = true
        val idempotent = lastRawDepth != null && lastRawSpan != null &&
            lastRawDepth == d && lastRawSpan == span
        lastRawDepth = d
        lastRawSpan = span

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfledgebeamMark.CLAMPED
            }
            evaluateProp() -> lastMark = ShelfledgebeamMark.NEEDS_PROP
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfledgebeamMark.IDEMPOTENT
            }
            else -> lastMark = ShelfledgebeamMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSpan(s: Float): LedgeBeamState {
        if (stage == ShelfledgebeamStage.Failed) {
            return reject()
        }
        // 判据⑥：未设梁厚时跨距动作被拒，快照保持空态。
        if (!depthSet) {
            return reject()
        }
        if (s.isNaN() || s.isInfinite()) {
            fail("跨距非有限值：$s")
            return state
        }

        val clamped = s < SPAN_MIN || s > SPAN_MAX
        span = s.coerceIn(SPAN_MIN, SPAN_MAX)
        val idempotent = lastRawDepth != null && lastRawSpan != null &&
            lastRawDepth == depth && lastRawSpan == s
        lastRawDepth = depth
        lastRawSpan = s

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfledgebeamMark.CLAMPED
            }
            evaluateProp() -> lastMark = ShelfledgebeamMark.NEEDS_PROP
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfledgebeamMark.IDEMPOTENT
            }
            else -> lastMark = ShelfledgebeamMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): LedgeBeamState {
        depth = DEPTH_MIN
        span = SPAN_MIN
        depthSet = false
        lastRawDepth = null
        lastRawSpan = null
        wasNeedsProp = false
        degraded = false
        stage = ShelfledgebeamStage.Empty
        reason = null
        lastMark = ShelfledgebeamMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfledgebeamStage.Failed) {
            return
        }
        stage = when {
            !depthSet -> ShelfledgebeamStage.Empty
            degraded -> ShelfledgebeamStage.Degraded
            else -> ShelfledgebeamStage.Ready
        }
    }

    private fun reject(): LedgeBeamState {
        lastMark = ShelfledgebeamMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfledgebeamStage.Failed
        lastMark = ShelfledgebeamMark.INVALID
    }

    private fun publish(): LedgeBeamState {
        val deflection = computeDeflection()
        state = LedgeBeamState(
            spec = LedgeBeamSpec(beamDepthMm = depth, spanMm = span),
            deflection = deflection,
            needsProp = deflection > PROP_THRESHOLD,
        )
        return state
    }

    /** 挠度 = min(1, 跨距/1800×0.6 + (1 − 梁厚/60)×0.4)，钳到 [0, 1]（判据③）。 */
    private fun computeDeflection(): Float {
        val spanTerm = span / SPAN_MAX * 0.6f
        val depthTerm = (1f - depth / DEPTH_MAX) * 0.4f
        return min(DEFLECTION_MAX, (spanTerm + depthTerm).coerceIn(0f, DEFLECTION_MAX))
    }

    /** 合取从属标记：false→true 边沿才累计加撑计数，两个 setter 共用本段判定，同记录不双计。 */
    private fun evaluateProp(): Boolean {
        val nextNeed = computeDeflection() > PROP_THRESHOLD
        if (nextNeed && !wasNeedsProp) {
            degraded = true
            stats = stats.copy(needsPropCount = stats.needsPropCount + 1)
        }
        wasNeedsProp = nextNeed
        return nextNeed
    }
}
