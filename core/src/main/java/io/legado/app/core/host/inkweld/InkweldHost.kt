package io.legado.app.core.host.inkweld

import kotlin.math.min

/**
 * 木犀草墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，草量与明矾比钳制、
 * 澄黄明亮折算与沉淀判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① weldG 钳到 [0, 70]，越界计 clamped。
 * - ② alumRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ clarity = min(1, 草量/70×0.6 + (1-明矾比)×0.4)，钳到 [0, 1]。
 * - ④ 明矾比 > 0.8 时 settled=true，计 settled。
 * - ⑤ 同草量同明矾重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / settled）/ Empty（未设草量）/ Failed。
 */
class InkweldHost {

    private companion object {
        /** 木犀草量下限 g（判据①）。 */
        const val WELD_MIN = 0f

        /** 木犀草量上限 g（判据①）。 */
        const val WELD_MAX = 70f

        /** 明矾比下限（判据②）。 */
        const val ALUM_MIN = 0f

        /** 明矾比上限（判据②）。 */
        const val ALUM_MAX = 1f

        /** 草量折算分母：满明亮对应草量 70g（判据③）。 */
        const val WELD_BASE = 70f

        /** 草量权重（判据③）。 */
        const val WELD_WEIGHT = 0.6f

        /** 明矾权重（判据③）。 */
        const val ALUM_WEIGHT = 0.4f

        /** 明亮归一上限（判据③）。 */
        const val CLARITY_MAX = 1f

        /** 沉淀闸门：严格大于 0.8 才判沉淀（判据④）。 */
        const val SETTLE_GATE = 0.8f
    }

    /** 当前木犀草墨快照（不可变，外部只读）。 */
    var state: WeldState = WeldState(
        spec = WeldSpec(weldG = WELD_MIN, alumRatio = ALUM_MIN),
        clarity = 0f,
        settled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkweldStage = InkweldStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkweldMark = InkweldMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkweldStats = InkweldStats.Empty
        private set

    /** 当前木犀草量 g（已钳制）。 */
    private var weld: Float = WELD_MIN

    /** 当前明矾比（已钳制）。 */
    private var alum: Float = ALUM_MIN

    /** 是否已设草量（判据⑥ Empty 口径）。 */
    private var weldKnown: Boolean = false

    /** 当前沉淀标记（快照回读）。 */
    private var settled: Boolean = false

    /** 当前澄黄明亮归一值（快照回读）。 */
    private var clarity: Float = 0f

    /** 上一条原始草量；用于判据⑤幂等比对。 */
    private var rawWeld: Float? = null

    /** 上一条原始明矾比；用于判据⑤幂等比对。 */
    private var rawAlum: Float? = null

    /** 降级置位：发生过 clamped / settled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkweldEvent): WeldState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkweldEvent.SetWeld -> onSetWeld(event.g)
            is InkweldEvent.SetAlum -> onSetAlum(event.r)
            InkweldEvent.Reset -> onReset()
        }
    }

    private fun onSetWeld(g: Float): WeldState {
        if (stage == InkweldStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("木犀草量非有限值：$g")
            return state
        }

        val clamped = g < WELD_MIN || g > WELD_MAX
        weld = g.coerceIn(WELD_MIN, WELD_MAX)
        val idempotent = rawWeld != null && rawAlum != null && rawWeld == g && rawAlum == alum
        rawWeld = g
        weldKnown = true

        recomputeClarity()
        settled = isSettled()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkweldMark.CLAMPED
            }
            settled -> {
                // 沉淀归属明矾维度：草量事件只回读标记，不重复累计 settledCount。
                degraded = true
                lastMark = InkweldMark.SETTLED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkweldMark.IDEMPOTENT
            }
            else -> lastMark = InkweldMark.PLAIN
        }
        // 幂等早退仍计入 successCount：被接受的事件无论是否改值都计成功（S06）。
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAlum(r: Float): WeldState {
        if (stage == InkweldStage.Failed) {
            return reject()
        }
        // 判据⑥：未设草量时明矾上报被拒，快照保持 Empty。
        if (!weldKnown) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("明矾比非有限值：$r")
            return state
        }

        val clamped = r < ALUM_MIN || r > ALUM_MAX
        alum = r.coerceIn(ALUM_MIN, ALUM_MAX)
        val idempotent = rawWeld != null && rawAlum != null && rawWeld == weld && rawAlum == r
        rawAlum = r

        recomputeClarity()
        settled = isSettled()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkweldMark.CLAMPED
            }
            settled -> {
                degraded = true
                stats = stats.copy(settledCount = stats.settledCount + 1)
                lastMark = InkweldMark.SETTLED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkweldMark.IDEMPOTENT
            }
            else -> lastMark = InkweldMark.PLAIN
        }
        // 幂等早退仍计入 successCount：被接受的事件无论是否改值都计成功（S06）。
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): WeldState {
        weld = WELD_MIN
        alum = ALUM_MIN
        weldKnown = false
        settled = false
        clarity = 0f
        rawWeld = null
        rawAlum = null
        degraded = false
        stage = InkweldStage.Empty
        reason = null
        lastMark = InkweldMark.PLAIN
        return publish()
    }

    /** 判据③：澄黄明亮 = min(1, 草量/70×0.6 + (1-明矾比)×0.4)，再钳到 [0, 1]。 */
    private fun recomputeClarity() {
        val weldTerm = weld / WELD_BASE * WELD_WEIGHT
        val alumTerm = (1f - alum) * ALUM_WEIGHT
        clarity = min(CLARITY_MAX, (weldTerm + alumTerm).coerceIn(0f, CLARITY_MAX))
    }

    /** 判据④：钳制后明矾比严格大于 0.8 判沉淀。 */
    private fun isSettled(): Boolean {
        return alum > SETTLE_GATE
    }

    private fun refreshStage() {
        if (stage == InkweldStage.Failed) {
            return
        }
        stage = when {
            !weldKnown -> InkweldStage.Empty
            degraded -> InkweldStage.Degraded
            else -> InkweldStage.Ready
        }
    }

    private fun reject(): WeldState {
        lastMark = InkweldMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkweldStage.Failed
        lastMark = InkweldMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): WeldState {
        state = WeldState(
            spec = WeldSpec(weldG = weld, alumRatio = alum),
            clarity = clarity,
            settled = settled,
        )
        return state
    }
}
