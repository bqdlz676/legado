package io.legado.app.core.host.inktannin

import kotlin.math.min

/**
 * 单宁墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，单宁钳制、
 * 沉褐折算与泛绿判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① tanninG 钳到 [0, 90]，越界计 clamped。
 * - ② ironMordantRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ depth = min(1, 单宁/90×0.6 + 铁媒比×0.4)，钳到 [0, 1]。
 * - ④ ironMordantRatio < 0.2f 时 greenish=true，计 greenish。
 * - ⑤ 同单宁同铁媒幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / greenish）/ Empty（未设单宁）/ Failed。
 */
class InktanninHost {

    private companion object {
        /** 单宁量下限（判据①）。 */
        const val TANNIN_MIN = 0f

        /** 单宁量上限（判据①）。 */
        const val TANNIN_MAX = 90f

        /** 铁媒比下限（判据②）。 */
        const val RATIO_MIN = 0f

        /** 铁媒比上限（判据②）。 */
        const val RATIO_MAX = 1f

        /** 单宁折算分母：满沉褐对应单宁 90g（判据③）。 */
        const val TANNIN_BASE = 90f

        /** 单宁权重（判据③）。 */
        const val TANNIN_WEIGHT = 0.6f

        /** 铁媒比权重（判据③）。 */
        const val RATIO_WEIGHT = 0.4f

        /** 沉褐深度归一上限（判据③）。 */
        const val DEPTH_MAX = 1f

        /** 泛绿闸门：铁媒比严格低于该值判泛绿（判据④）。 */
        const val GREENISH_GATE = 0.2f
    }

    /** 当前单宁墨快照（不可变，外部只读）。 */
    var state: TanninState = TanninState(
        spec = TanninSpec(tanninG = 0f, ironMordantRatio = 0f),
        depth = 0f,
        greenish = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InktanninStage = InktanninStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InktanninMark = InktanninMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InktanninStats = InktanninStats.Empty
        private set

    /** 当前单宁量（已钳制）。 */
    private var tanninG: Float = 0f

    /** 当前铁媒比（已钳制）。 */
    private var ratio: Float = 0f

    /** 是否已设单宁量（判据⑥ Empty 口径）。 */
    private var tanninKnown: Boolean = false

    /** 当前泛绿标记（快照回读）。 */
    private var greenish: Boolean = false

    /** 当前沉褐深度（快照回读）。 */
    private var depth: Float = 0f

    /** 上一条原始单宁量；用于判据⑤幂等比对。 */
    private var rawTannin: Float? = null

    /** 上一条原始铁媒比；用于判据⑤幂等比对。 */
    private var rawRatio: Float? = null

    /** 降级置位：发生过 clamped / greenish 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InktanninEvent): TanninState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InktanninEvent.SetTannin -> onSetTannin(event.g)
            is InktanninEvent.SetMordant -> onSetMordant(event.r)
            InktanninEvent.Reset -> onReset()
        }
    }

    private fun onSetTannin(g: Float): TanninState {
        if (stage == InktanninStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("单宁量非有限值：$g")
            return state
        }
        tanninKnown = true

        // 判据⑤：连续同单宁同铁媒幂等，早退不改状态，避免重复累加泛绿 / 钳制计数。
        val idempotent = rawTannin != null && rawTannin == g && rawRatio != null && rawRatio == ratio
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InktanninMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < TANNIN_MIN || g > TANNIN_MAX
        tanninG = g.coerceIn(TANNIN_MIN, TANNIN_MAX)
        rawTannin = g
        rawRatio = ratio

        recomputeDepth()
        greenish = ratio < GREENISH_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InktanninMark.CLAMPED
            }
            greenish -> {
                degraded = true
                stats = stats.copy(greenishCount = stats.greenishCount + 1)
                lastMark = InktanninMark.GREENISH
            }
            else -> lastMark = InktanninMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMordant(r: Float): TanninState {
        if (stage == InktanninStage.Failed) {
            return reject()
        }
        // 判据⑥：未设单宁时铁媒比上报被拒，快照保持 Empty。
        if (!tanninKnown) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("铁媒比非有限值：$r")
            return state
        }

        // 判据⑤：连续同铁媒同单宁幂等，早退不改状态。
        val idempotent = rawTannin != null && rawRatio != null && rawRatio == r
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InktanninMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < RATIO_MIN || r > RATIO_MAX
        ratio = r.coerceIn(RATIO_MIN, RATIO_MAX)
        rawRatio = r

        recomputeDepth()
        greenish = ratio < GREENISH_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InktanninMark.CLAMPED
            }
            greenish -> {
                degraded = true
                stats = stats.copy(greenishCount = stats.greenishCount + 1)
                lastMark = InktanninMark.GREENISH
            }
            else -> lastMark = InktanninMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): TanninState {
        tanninG = 0f
        ratio = 0f
        tanninKnown = false
        greenish = false
        depth = 0f
        rawTannin = null
        rawRatio = null
        degraded = false
        stage = InktanninStage.Empty
        reason = null
        lastMark = InktanninMark.PLAIN
        return publish()
    }

    /** 判据③：沉褐深度 = min(1, 单宁/90×0.6 + 铁媒比×0.4)，再钳到 [0, 1]。 */
    private fun recomputeDepth() {
        val tanninRatio = tanninG / TANNIN_BASE
        val raw = tanninRatio * TANNIN_WEIGHT + ratio * RATIO_WEIGHT
        depth = min(DEPTH_MAX, raw.coerceIn(0f, DEPTH_MAX))
    }

    private fun refreshStage() {
        if (stage == InktanninStage.Failed) {
            return
        }
        stage = when {
            !tanninKnown -> InktanninStage.Empty
            degraded -> InktanninStage.Degraded
            else -> InktanninStage.Ready
        }
    }

    private fun reject(): TanninState {
        lastMark = InktanninMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InktanninStage.Failed
        lastMark = InktanninMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): TanninState {
        state = TanninState(
            spec = TanninSpec(tanninG = tanninG, ironMordantRatio = ratio),
            depth = depth,
            greenish = greenish,
        )
        return state
    }
}
