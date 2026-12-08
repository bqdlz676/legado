package io.legado.app.core.host.inkmummy

import io.legado.app.core.host.inkmummy.MummySpec
import io.legado.app.core.host.inkmummy.MummyState
import io.legado.app.core.host.inkmummy.InkmummyEvent
import io.legado.app.core.host.inkmummy.InkmummyMark
import io.legado.app.core.host.inkmummy.InkmummyStage
import io.legado.app.core.host.inkmummy.InkmummyStats
import kotlin.math.min

/**
 * 木乃伊棕墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，比例 / 遍数钳制、
 * 遮盖力折算与结块判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① resinRatio 钳到 [0, 1]，越界计 clamped。
 * - ② grindPasses 钳到 [0, 200]，越界计 clamped。
 * - ③ opacity = min(1, 比例×0.5 + 遍数/200×0.5)，钳到 [0, 1]。
 * - ④ grindPasses < 20 时 clumped=true，计 clumped。
 * - ⑤ 同比例同遍数幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / clumped）/ Empty（未设树脂）/ Failed。
 */
class InkmummyHost {

    private companion object {
        /** 树脂比例下限（判据①）。 */
        const val RATIO_MIN = 0f

        /** 树脂比例上限（判据①）。 */
        const val RATIO_MAX = 1f

        /** 遍数下限（判据②）。 */
        const val PASSES_MIN = 0

        /** 遍数上限（判据②）。 */
        const val PASSES_MAX = 200

        /** 遍数折算基准：200 遍时遍数项为 1（判据③）。 */
        const val PASSES_BASE = 200f

        /** 比例项权重（判据③）。 */
        const val RATIO_WEIGHT = 0.5f

        /** 遍数项权重（判据③）。 */
        const val PASSES_WEIGHT = 0.5f

        /** 遮盖力下限（判据③）。 */
        const val OPACITY_MIN = 0f

        /** 遮盖力上限（判据③）。 */
        const val OPACITY_MAX = 1f

        /** 结块闸门：遍数严格小于 20 才计入（判据④）。 */
        const val CLUMP_GATE = 20
    }

    /** 当前棕墨快照（不可变，外部只读）。 */
    var state: MummyState = MummyState(
        spec = MummySpec(resinRatio = RATIO_MIN, grindPasses = PASSES_MIN),
        opacity = 0f,
        clumped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkmummyStage = InkmummyStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkmummyMark = InkmummyMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkmummyStats = InkmummyStats.Empty
        private set

    /** 当前比例（已钳制）。 */
    private var ratio: Float = RATIO_MIN

    /** 当前遍数（已钳制）。 */
    private var passes: Int = PASSES_MIN

    /** 是否已设树脂（判据⑥ Empty 口径）。 */
    private var ratioKnown: Boolean = false

    /** 遍数是否已上报；结块判定需两维齐套（判据④）。 */
    private var passesSet: Boolean = false

    /** 当前结块标记（快照回读）。 */
    private var clumped: Boolean = false

    /** 当前遮盖力（快照回读）。 */
    private var opacity: Float = 0f

    /** 上一条原始比例；用于判据⑤幂等比对。 */
    private var rawRatio: Float? = null

    /** 上一条原始遍数；用于判据⑤幂等比对。 */
    private var rawPasses: Int? = null

    /** 降级置位：发生过 clamped / clumped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkmummyEvent): MummyState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkmummyEvent.SetRatio -> onSetRatio(event.v)
            is InkmummyEvent.SetPasses -> onSetPasses(event.n)
            InkmummyEvent.Reset -> onReset()
        }
    }

    private fun onSetRatio(v: Float): MummyState {
        if (stage == InkmummyStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("树脂比例非有限值：$v")
            return state
        }
        ratioKnown = true

        // 判据⑤：连续同比例同遍数幂等，早退不改状态，避免重复累加结块 / 钳制计数。
        val idempotent = rawRatio != null && rawRatio == v && rawPasses != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkmummyMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < RATIO_MIN || v > RATIO_MAX
        ratio = v.coerceIn(RATIO_MIN, RATIO_MAX)
        rawRatio = v

        // 判据④：遍数未上报时不据默认零值判结块；齐套后按 false→true 跃迁落账一次。
        val wasClumped = clumped
        recomputeOpacity()
        val clumpedNow = passesSet && passes < CLUMP_GATE
        clumped = clumpedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkmummyMark.CLAMPED
            }
            clumpedNow -> {
                degraded = true
                if (!wasClumped) {
                    stats = stats.copy(clumpedCount = stats.clumpedCount + 1)
                }
                lastMark = InkmummyMark.CLUMPED
            }
            else -> lastMark = InkmummyMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPasses(n: Int): MummyState {
        if (stage == InkmummyStage.Failed) {
            return reject()
        }
        // 判据⑥：未设树脂时遍数上报被拒，快照保持 Empty。
        if (!ratioKnown) {
            return reject()
        }

        // 判据⑤：连续同遍数同比例幂等，早退不改状态。
        val idempotent = rawRatio != null && rawPasses != null && rawPasses == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkmummyMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < PASSES_MIN || n > PASSES_MAX
        passes = n.coerceIn(PASSES_MIN, PASSES_MAX)
        rawPasses = n
        passesSet = true

        // 判据④：只在 false→true 跃迁时落一次结块账，重复落定事件不重复累计。
        val wasClumped = clumped
        recomputeOpacity()
        val clumpedNow = passes < CLUMP_GATE
        clumped = clumpedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkmummyMark.CLAMPED
            }
            clumpedNow -> {
                degraded = true
                if (!wasClumped) {
                    stats = stats.copy(clumpedCount = stats.clumpedCount + 1)
                }
                lastMark = InkmummyMark.CLUMPED
            }
            else -> lastMark = InkmummyMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：遮盖力 = min(1, 比例×0.5 + 遍数/200×0.5)，再钳到 [0, 1]。 */
    private fun recomputeOpacity() {
        val ratioPart = ratio * RATIO_WEIGHT
        val passesPart = passes.toFloat() / PASSES_BASE * PASSES_WEIGHT
        val rawOpacity = ratioPart + passesPart
        opacity = min(OPACITY_MAX, rawOpacity.coerceIn(OPACITY_MIN, OPACITY_MAX))
    }

    private fun onReset(): MummyState {
        ratio = RATIO_MIN
        passes = PASSES_MIN
        ratioKnown = false
        passesSet = false
        clumped = false
        opacity = 0f
        rawRatio = null
        rawPasses = null
        degraded = false
        stage = InkmummyStage.Empty
        reason = null
        lastMark = InkmummyMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkmummyStage.Failed) {
            return
        }
        stage = when {
            !ratioKnown -> InkmummyStage.Empty
            degraded -> InkmummyStage.Degraded
            else -> InkmummyStage.Ready
        }
    }

    private fun reject(): MummyState {
        lastMark = InkmummyMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkmummyStage.Failed
        lastMark = InkmummyMark.INVALID
    }

    private fun publish(): MummyState {
        state = MummyState(
            spec = MummySpec(resinRatio = ratio, grindPasses = passes),
            opacity = opacity,
            clumped = clumped,
        )
        return state
    }
}
