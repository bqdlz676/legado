package io.legado.app.core.host.readingoriel

import io.legado.app.core.host.readingoriel.OrielSpec
import io.legado.app.core.host.readingoriel.OrielState
import io.legado.app.core.host.readingoriel.ReadingorielEvent
import io.legado.app.core.host.readingoriel.ReadingorielMark
import io.legado.app.core.host.readingoriel.ReadingorielStage
import io.legado.app.core.host.readingoriel.ReadingorielStats
import kotlin.math.min

/**
 * 阅读凸窗状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，进深钳制、
 * 视野折算与西晒判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① projectionDp 钳到 [200, 900]，越界计 clamped。
 * - ② glassRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ outlook = min(1, projectionDp/900 × 0.5 + glassRatio × 0.5)，钳到 [0,1]。
 * - ④ glassRatio > 0.85 且 projectionDp > 700 时 sunBaked=true，计 sunBaked；西晒判定
 *   需两维齐套，且只在 false→true 跃迁时落一次账，重复落定事件不重复累计。
 * - ⑤ 同进深同窗比幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / sunBaked）/ Empty（未设凸出）/ Failed。
 */
class ReadingorielHost {

    private companion object {
        /** 进深下限（判据①）。 */
        const val PROJECTION_MIN = 200f

        /** 进深上限（判据①）。 */
        const val PROJECTION_MAX = 900f

        /** 采光比下限（判据②）。 */
        const val GLASS_MIN = 0f

        /** 采光比上限（判据②）。 */
        const val GLASS_MAX = 1f

        /** 西晒进深阈值：进深严格大于该值才可能西晒（判据④）。 */
        const val BAKED_PROJECTION = 700f

        /** 西晒采光比阈值：采光比严格大于该值才可能西晒（判据④）。 */
        const val BAKED_GLASS = 0.85f
    }

    /** 当前凸窗快照（不可变，外部只读）。 */
    var state: OrielState = OrielState(
        spec = OrielSpec(projectionDp = PROJECTION_MIN, glassRatio = 0f),
        outlook = 0f,
        sunBaked = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingorielStage = ReadingorielStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingorielMark = ReadingorielMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingorielStats = ReadingorielStats.Empty
        private set

    /** 当前凸出进深（已钳制）。 */
    private var projection: Float = PROJECTION_MIN

    /** 当前三面采光比（已钳制）。 */
    private var glass: Float = 0f

    /** 是否已设凸出进深（判据⑥ Empty 口径）。 */
    private var projectionKnown: Boolean = false

    /** 当前西晒标记（快照回读）。 */
    private var sunBaked: Boolean = false

    /** 当前视野度（快照回读）。 */
    private var outlook: Float = 0f

    /** 上一条原始进深；用于判据⑤幂等比对。 */
    private var rawProjection: Float? = null

    /** 上一条原始采光比；用于判据⑤幂等比对。 */
    private var rawGlass: Float? = null

    /** 降级置位：发生过 clamped / sunBaked 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingorielEvent): OrielState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingorielEvent.SetProjection -> onSetProjection(event.p)
            is ReadingorielEvent.SetGlass -> onSetGlass(event.g)
            ReadingorielEvent.Reset -> onReset()
        }
    }

    private fun onSetProjection(p: Float): OrielState {
        if (stage == ReadingorielStage.Failed) {
            return reject()
        }
        if (p.isNaN() || p.isInfinite()) {
            fail("凸出进深非有限值：$p")
            return state
        }
        projectionKnown = true

        // 判据⑤：连续同进深幂等（采光比未动），早退不改状态，避免重复累加西晒 / 钳制计数。
        val idempotent = rawProjection != null && rawProjection == p
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingorielMark.IDEMPOTENT
            return publish()
        }

        val clamped = p < PROJECTION_MIN || p > PROJECTION_MAX
        projection = p.coerceIn(PROJECTION_MIN, PROJECTION_MAX)
        rawProjection = p

        recomputeOutlook()
        // 判据④：次维（采光比）未上报时不据默认零值判西晒；齐套后按 false→true 跃迁落账一次。
        val wasSunBaked = sunBaked
        val sunBakedNow = rawGlass != null && glass > BAKED_GLASS && projection > BAKED_PROJECTION
        sunBaked = sunBakedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingorielMark.CLAMPED
            }
            sunBakedNow -> {
                degraded = true
                if (!wasSunBaked) {
                    stats = stats.copy(sunBakedCount = stats.sunBakedCount + 1)
                }
                lastMark = ReadingorielMark.SUNBAKED
            }
            else -> lastMark = ReadingorielMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGlass(g: Float): OrielState {
        if (stage == ReadingorielStage.Failed) {
            return reject()
        }
        // 判据⑥：未设凸出进深时采光比上报被拒，快照保持 Empty。
        if (!projectionKnown) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("采光比非有限值：$g")
            return state
        }

        // 判据⑤：连续同窗比幂等（进深未动），早退不改状态。
        val idempotent = rawGlass != null && rawGlass == g
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingorielMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < GLASS_MIN || g > GLASS_MAX
        glass = g.coerceIn(GLASS_MIN, GLASS_MAX)
        rawGlass = g

        recomputeOutlook()
        val wasSunBaked = sunBaked
        val sunBakedNow = glass > BAKED_GLASS && projection > BAKED_PROJECTION
        sunBaked = sunBakedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingorielMark.CLAMPED
            }
            sunBakedNow -> {
                degraded = true
                if (!wasSunBaked) {
                    stats = stats.copy(sunBakedCount = stats.sunBakedCount + 1)
                }
                lastMark = ReadingorielMark.SUNBAKED
            }
            else -> lastMark = ReadingorielMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): OrielState {
        projection = PROJECTION_MIN
        glass = 0f
        projectionKnown = false
        sunBaked = false
        outlook = 0f
        rawProjection = null
        rawGlass = null
        degraded = false
        stage = ReadingorielStage.Empty
        reason = null
        lastMark = ReadingorielMark.PLAIN
        return publish()
    }

    /** 判据③：视野度 = min(1, 进深/900 × 0.5 + 采光比 × 0.5)，再钳到 [0,1]。 */
    private fun recomputeOutlook() {
        val projectionPart = projection / PROJECTION_MAX * 0.5f
        val glassPart = glass * 0.5f
        outlook = min(1f, projectionPart + glassPart).coerceIn(0f, 1f)
    }

    private fun refreshStage() {
        if (stage == ReadingorielStage.Failed) {
            return
        }
        stage = when {
            !projectionKnown -> ReadingorielStage.Empty
            degraded -> ReadingorielStage.Degraded
            else -> ReadingorielStage.Ready
        }
    }

    private fun reject(): OrielState {
        lastMark = ReadingorielMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingorielStage.Failed
        lastMark = ReadingorielMark.INVALID
    }

    private fun publish(): OrielState {
        state = OrielState(
            spec = OrielSpec(projectionDp = projection, glassRatio = glass),
            outlook = outlook,
            sunBaked = sunBaked,
        )
        return state
    }
}
