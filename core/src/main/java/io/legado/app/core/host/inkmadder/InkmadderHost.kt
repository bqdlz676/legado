package io.legado.app.core.host.inkmadder

import io.legado.app.core.host.inkmadder.InkmadderEvent
import io.legado.app.core.host.inkmadder.InkmadderMark
import io.legado.app.core.host.inkmadder.InkmadderStage
import io.legado.app.core.host.inkmadder.InkmadderStats
import io.legado.app.core.host.inkmadder.MadderSpec
import io.legado.app.core.host.inkmadder.MadderState
import kotlin.math.min

/**
 * 茜草墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，根龄 / 遍数钳制、
 * 红调纯度折算与发暗判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① rootAgeYears 钳到 [1, 15]，越界计 clamped。
 * - ② extractPasses 钳到 [1, 12]，越界计 clamped。
 * - ③ purity = min(1, (15-根龄)/14×0.5 + 遍数/12×0.5)，钳到 [0, 1]。
 * - ④ rootAgeYears > 8 时 darkened=true，计 darkened；只在 false→true 跃迁时落一次账，
 *   重复落定事件不重复累计。
 * - ⑤ 同龄同遍幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / darkened）/ Empty（未设根龄）/ Failed。
 */
class InkmadderHost {

    private companion object {
        /** 根龄下限（年，判据①）。 */
        const val AGE_MIN = 1

        /** 根龄上限（年，判据①）。 */
        const val AGE_MAX = 15

        /** 根龄折算满档基准：15 年时龄项为 0（判据③）。 */
        const val AGE_BASE = 15f

        /** 根龄折算跨度：15 - 1 = 14（判据③）。 */
        const val AGE_GAP = 14f

        /** 根龄项权重（判据③）。 */
        const val AGE_WEIGHT = 0.5f

        /** 遍数下限（判据②）。 */
        const val PASS_MIN = 1

        /** 遍数上限（判据②）。 */
        const val PASS_MAX = 12

        /** 遍数折算基准：12 遍时遍数项为 1（判据③）。 */
        const val PASS_BASE = 12f

        /** 遍数项权重（判据③）。 */
        const val PASS_WEIGHT = 0.5f

        /** 纯度下限（判据③）。 */
        const val PURITY_MIN = 0f

        /** 纯度上限（判据③）。 */
        const val PURITY_MAX = 1f

        /** 发暗闸门：根龄严格大于 8 年才计入发暗（判据④）。 */
        const val DARKEN_GATE = 8
    }

    /** 当前茜草墨快照（不可变，外部只读）。 */
    var state: MadderState = MadderState(
        spec = MadderSpec(rootAgeYears = AGE_MIN, extractPasses = PASS_MIN),
        purity = 0f,
        darkened = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkmadderStage = InkmadderStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkmadderMark = InkmadderMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkmadderStats = InkmadderStats.Empty
        private set

    /** 当前根龄（已钳制）。 */
    private var age: Int = AGE_MIN

    /** 当前浸提遍数（已钳制）。 */
    private var passes: Int = PASS_MIN

    /** 是否已设根龄（判据⑥ Empty 口径）。 */
    private var ageKnown: Boolean = false

    /** 当前发暗标记（快照回读）。 */
    private var darkened: Boolean = false

    /** 当前红调纯度（快照回读）。 */
    private var purity: Float = 0f

    /** 上一条原始根龄；用于判据⑤幂等比对。 */
    private var rawAge: Int? = null

    /** 上一条原始遍数；用于判据⑤幂等比对。 */
    private var rawPasses: Int? = null

    /** 降级置位：发生过 clamped / darkened 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkmadderEvent): MadderState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkmadderEvent.SetAge -> onSetAge(event.n)
            is InkmadderEvent.SetPasses -> onSetPasses(event.n)
            InkmadderEvent.Reset -> onReset()
        }
    }

    private fun onSetAge(n: Int): MadderState {
        if (stage == InkmadderStage.Failed) {
            return reject()
        }
        ageKnown = true

        // 判据⑤：连续同龄同遍幂等，早退不改状态，避免重复累加发暗 / 钳制计数。
        val idempotent = rawAge != null && rawAge == n && rawPasses != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkmadderMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < AGE_MIN || n > AGE_MAX
        age = n.coerceIn(AGE_MIN, AGE_MAX)
        rawAge = n

        recomputePurity()
        // 发暗由根龄闸门判定；只在 false→true 跃迁时落一次账，遍数事件只回读快照标记。
        val wasDarkened = darkened
        val darkenedNow = age > DARKEN_GATE
        darkened = darkenedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkmadderMark.CLAMPED
            }
            darkenedNow -> {
                degraded = true
                if (!wasDarkened) {
                    stats = stats.copy(darkenedCount = stats.darkenedCount + 1)
                }
                lastMark = InkmadderMark.DARKENED
            }
            else -> lastMark = InkmadderMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPasses(n: Int): MadderState {
        if (stage == InkmadderStage.Failed) {
            return reject()
        }
        // 判据⑥：未设根龄时遍数上报被拒，快照保持 Empty。
        if (!ageKnown) {
            return reject()
        }

        // 判据⑤：连续同遍同龄幂等，早退不改状态。
        val idempotent = rawAge != null && rawPasses != null && rawPasses == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkmadderMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < PASS_MIN || n > PASS_MAX
        passes = n.coerceIn(PASS_MIN, PASS_MAX)
        rawPasses = n

        recomputePurity()
        val wasDarkened = darkened
        val darkenedNow = age > DARKEN_GATE
        darkened = darkenedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkmadderMark.CLAMPED
            }
            darkenedNow -> {
                degraded = true
                if (!wasDarkened) {
                    stats = stats.copy(darkenedCount = stats.darkenedCount + 1)
                }
                lastMark = InkmadderMark.DARKENED
            }
            else -> lastMark = InkmadderMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：纯度 = min(1, (15-根龄)/14×0.5 + 遍数/12×0.5)，再钳到 [0, 1]。 */
    private fun recomputePurity() {
        val agePart = (AGE_BASE - age.toFloat()) / AGE_GAP * AGE_WEIGHT
        val passPart = passes.toFloat() / PASS_BASE * PASS_WEIGHT
        val rawPurity = agePart + passPart
        purity = min(PURITY_MAX, rawPurity.coerceIn(PURITY_MIN, PURITY_MAX))
    }

    private fun onReset(): MadderState {
        age = AGE_MIN
        passes = PASS_MIN
        ageKnown = false
        darkened = false
        purity = 0f
        rawAge = null
        rawPasses = null
        degraded = false
        stage = InkmadderStage.Empty
        reason = null
        lastMark = InkmadderMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkmadderStage.Failed) {
            return
        }
        stage = when {
            !ageKnown -> InkmadderStage.Empty
            degraded -> InkmadderStage.Degraded
            else -> InkmadderStage.Ready
        }
    }

    private fun reject(): MadderState {
        lastMark = InkmadderMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包输入恒为 Int，无非法浮点可进；保留分支与 Failed 态以对齐三包四态契约。
        reason = reasonText
        stage = InkmadderStage.Failed
        lastMark = InkmadderMark.INVALID
    }

    private fun publish(): MadderState {
        state = MadderState(
            spec = MadderSpec(rootAgeYears = age, extractPasses = passes),
            purity = purity,
            darkened = darkened,
        )
        return state
    }
}
