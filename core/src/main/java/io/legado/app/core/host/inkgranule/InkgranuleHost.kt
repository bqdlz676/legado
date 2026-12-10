package io.legado.app.core.host.inkgranule

import io.legado.app.core.host.inkgranule.InkgranuleEvent
import io.legado.app.core.host.inkgranule.InkgranuleMark
import io.legado.app.core.host.inkgranule.InkgranuleStage
import io.legado.app.core.host.inkgranule.InkgranuleStats
import io.legado.app.core.host.inkgranule.GranuleSpec
import io.legado.app.core.host.inkgranule.GranuleState
import kotlin.math.min

/**
 * 墨粒状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，时长 / 胶重比钳制、
 * 细腻度折算与再研判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① grindMin 钳到 [0, 60]，计 clamped。
 * - ② glueRatio 钳到 [0, 0.5]，计 clamped。
 * - ③ fineness = min(1, grindMin/45 × 0.7 + glueRatio × 0.6)，钳到 [0, 1]。
 * - ④ fineness < 0.5 时 grindMore=true，计 grindMore；再研判定需两维齐套，且只在
 *   false→true 跃迁时落一次账，重复落定事件不重复累计。
 * - ⑤ 同时长同胶比幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / grindMore）/ Empty（未设时长）/ Failed。
 */
class InkgranuleHost {

    private companion object {
        /** 研磨时长下限（判据①）。 */
        const val GRIND_MIN = 0f

        /** 研磨时长上限（判据①）。 */
        const val GRIND_MAX = 60f

        /** 胶重比下限（判据②）。 */
        const val GLUE_MIN = 0f

        /** 胶重比上限（判据②）。 */
        const val GLUE_MAX = 0.5f

        /** 细腻度上限（判据③）。 */
        const val FINENESS_MAX = 1f

        /** 满研时长基准（判据③）。 */
        const val GRIND_BASE = 45f

        /** 时长项权重（判据③）。 */
        const val GRIND_WEIGHT = 0.7f

        /** 胶重比项权重（判据③）。 */
        const val GLUE_WEIGHT = 0.6f

        /** 再研阈值：细腻度严格低于此值判需再研（判据④）。 */
        const val MORE_FINENESS = 0.5f
    }

    /** 当前墨粒快照（不可变，外部只读）。 */
    var state: GranuleState = GranuleState(
        spec = GranuleSpec(grindMin = 0f, glueRatio = 0f),
        fineness = 0f,
        grindMore = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkgranuleStage = InkgranuleStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkgranuleMark = InkgranuleMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkgranuleStats = InkgranuleStats.Empty
        private set

    /** 当前研磨时长（已钳制）。 */
    private var grindMin: Float = 0f

    /** 当前胶重比（已钳制）。 */
    private var glueRatio: Float = 0f

    /** 是否已设时长（判据⑥ Empty 口径）。 */
    private var grindKnown: Boolean = false

    /** 是否已设胶重比；再研判定需两维齐套（判据④）。 */
    private var glueKnown: Boolean = false

    /** 当前需再研标志（快照回读）。 */
    private var grindMore: Boolean = false

    /** 当前细腻度（快照回读）。 */
    private var fineness: Float = 0f

    /** 上一条原始时长；用于判据⑤幂等比对。 */
    private var rawGrind: Float? = null

    /** 上一条原始胶重比；用于判据⑤幂等比对。 */
    private var rawGlue: Float? = null

    /** 降级置位：发生过 clamped / grindMore 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkgranuleEvent): GranuleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkgranuleEvent.SetGrind -> onSetGrind(event.min)
            is InkgranuleEvent.SetGlue -> onSetGlue(event.r)
            InkgranuleEvent.Reset -> onReset()
        }
    }

    private fun onSetGrind(min: Float): GranuleState {
        if (stage == InkgranuleStage.Failed) {
            return reject()
        }
        if (min.isNaN() || min.isInfinite()) {
            fail("研磨时长非有限值：$min")
            return state
        }
        grindKnown = true

        // 判据⑤：连续同时长（另一维未设时本维重复即可）幂等，早退不改状态，避免重复累加再研 / 钳制计数。
        val idempotent = rawGrind != null && rawGrind == min && (rawGlue == null || rawGlue == glueRatio)
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkgranuleMark.IDEMPOTENT
            return publish()
        }

        val clamped = min < GRIND_MIN || min > GRIND_MAX
        grindMin = min.coerceIn(GRIND_MIN, GRIND_MAX)
        rawGrind = min

        // 判据④：次维（胶重比）未上报时不据默认零值判再研；齐套后按 false→true 跃迁落账一次。
        recomputeFineness()
        val wasGrindMore = grindMore
        val grindMoreNow = glueKnown && fineness < MORE_FINENESS
        grindMore = grindMoreNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkgranuleMark.CLAMPED
            }
            grindMoreNow -> {
                degraded = true
                if (!wasGrindMore) {
                    stats = stats.copy(grindMoreCount = stats.grindMoreCount + 1)
                }
                lastMark = InkgranuleMark.GRIND_MORE
            }
            else -> lastMark = InkgranuleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGlue(r: Float): GranuleState {
        if (stage == InkgranuleStage.Failed) {
            return reject()
        }
        // 判据⑥：未设时长时胶重比动作被拒，快照保持 Empty。
        if (!grindKnown) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("胶重比非有限值：$r")
            return state
        }

        // 判据⑤：连续同胶比（另一维未设时本维重复即可）幂等，早退不改状态。
        val idempotent = rawGlue != null && rawGlue == r && (rawGrind == null || rawGrind == grindMin)
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkgranuleMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < GLUE_MIN || r > GLUE_MAX
        glueRatio = r.coerceIn(GLUE_MIN, GLUE_MAX)
        rawGlue = r
        glueKnown = true

        recomputeFineness()
        val wasGrindMore = grindMore
        val grindMoreNow = fineness < MORE_FINENESS
        grindMore = grindMoreNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkgranuleMark.CLAMPED
            }
            grindMoreNow -> {
                degraded = true
                if (!wasGrindMore) {
                    stats = stats.copy(grindMoreCount = stats.grindMoreCount + 1)
                }
                lastMark = InkgranuleMark.GRIND_MORE
            }
            else -> lastMark = InkgranuleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): GranuleState {
        grindMin = 0f
        glueRatio = 0f
        grindKnown = false
        glueKnown = false
        grindMore = false
        fineness = 0f
        rawGrind = null
        rawGlue = null
        degraded = false
        stage = InkgranuleStage.Empty
        reason = null
        lastMark = InkgranuleMark.PLAIN
        return publish()
    }

    /** 判据③：细腻度 = min(1, 时长/45 × 0.7 + 胶重比 × 0.6)，钳到 [0, 1]。 */
    private fun recomputeFineness() {
        if (!grindKnown) {
            fineness = 0f
            return
        }
        val gluePart = if (glueKnown) glueRatio else 0f
        val raw = grindMin / GRIND_BASE * GRIND_WEIGHT + gluePart * GLUE_WEIGHT
        fineness = min(FINENESS_MAX, raw.coerceIn(0f, FINENESS_MAX))
    }

    private fun refreshStage() {
        if (stage == InkgranuleStage.Failed) {
            return
        }
        stage = when {
            !grindKnown -> InkgranuleStage.Empty
            degraded -> InkgranuleStage.Degraded
            else -> InkgranuleStage.Ready
        }
    }

    private fun reject(): GranuleState {
        lastMark = InkgranuleMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkgranuleStage.Failed
        lastMark = InkgranuleMark.INVALID
    }

    private fun publish(): GranuleState {
        state = GranuleState(
            spec = GranuleSpec(grindMin = grindMin, glueRatio = glueRatio),
            fineness = fineness,
            grindMore = grindMore,
        )
        return state
    }
}
