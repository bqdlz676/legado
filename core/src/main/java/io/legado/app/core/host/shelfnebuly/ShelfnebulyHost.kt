package io.legado.app.core.host.shelfnebuly

import kotlin.math.min

/**
 * 波浪饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，波峰 / 系数钳制、
 * 起伏折算与断续判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① crestCount 钳到 [2, 40]，越界计 clamped。
 * - ② asymmetry 钳到 [0, 1]，越界计 clamped。
 * - ③ undulation = min(1, 波峰/40×0.6 + (1-系数)×0.4)，钳到 [0, 1]。
 * - ④ asymmetry > 0.8f 时 broken=true，计 broken。
 * - ⑤ 同峰同系数幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / broken）/ Empty（未设波峰）/ Failed。
 */
class ShelfnebulyHost {

    private companion object {
        /** 波峰下限（判据①）。 */
        const val CREST_MIN = 2

        /** 波峰上限（判据①）。 */
        const val CREST_MAX = 40

        /** 波峰折算基准：40 峰时波峰项为 1（判据③）。 */
        const val CREST_BASE = 40f

        /** 波峰项权重（判据③）。 */
        const val CREST_WEIGHT = 0.6f

        /** 系数下限（判据②）。 */
        const val ASYMM_MIN = 0f

        /** 系数上限（判据②）。 */
        const val ASYMM_MAX = 1f

        /** 系数项权重（判据③）。 */
        const val ASYMM_WEIGHT = 0.4f

        /** 起伏归一下限（判据③）。 */
        const val UNDULATION_MIN = 0f

        /** 起伏归一上限（判据③）。 */
        const val UNDULATION_MAX = 1f

        /** 断续闸门：系数严格大于 0.8 才判断续（判据④）。 */
        const val BROKEN_GATE = 0.8f
    }

    /** 当前波浪饰快照（不可变，外部只读）。 */
    var state: NebulyState = NebulyState(
        spec = NebulySpec(crestCount = CREST_MIN, asymmetry = 0f),
        undulation = 0f,
        broken = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfnebulyStage = ShelfnebulyStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfnebulyMark = ShelfnebulyMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfnebulyStats = ShelfnebulyStats.Empty
        private set

    /** 当前波峰数（已钳制）。 */
    private var crests: Int = CREST_MIN

    /** 当前非对称系数（已钳制）。 */
    private var asymmetry: Float = 0f

    /** 是否已设波峰（判据⑥ Empty 口径）。 */
    private var crestsKnown: Boolean = false

    /** 是否已设系数；未设前不触发断续标记，避免空数据误报。 */
    private var asymmetryKnown: Boolean = false

    /** 当前断续标记（快照回读）。 */
    private var broken: Boolean = false

    /** 当前连绵起伏度（快照回读）。 */
    private var undulation: Float = 0f

    /** 上一条原始波峰；用于判据⑤幂等比对。 */
    private var rawCrests: Int? = null

    /** 上一条原始系数；用于判据⑤幂等比对。 */
    private var rawAsymmetry: Float? = null

    /** 降级置位：发生过 clamped / broken 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfnebulyEvent): NebulyState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfnebulyEvent.SetCrests -> onSetCrests(event.n)
            is ShelfnebulyEvent.SetAsymmetry -> onSetAsymmetry(event.v)
            ShelfnebulyEvent.Reset -> onReset()
        }
    }

    private fun onSetCrests(n: Int): NebulyState {
        if (stage == ShelfnebulyStage.Failed) {
            return reject()
        }
        crestsKnown = true

        // 判据⑤：连续同峰同系数幂等，早退不改状态，避免重复累加断续 / 钳制计数。
        val idempotent = rawCrests != null && rawCrests == n && rawAsymmetry != null && rawAsymmetry == asymmetry
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfnebulyMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < CREST_MIN || n > CREST_MAX
        crests = n.coerceIn(CREST_MIN, CREST_MAX)
        rawCrests = n
        rawAsymmetry = asymmetry

        recomputeUndulation()
        // 断续由系数闸门判定：波峰事件只回读快照标记，不重复累计断续计数，避免同态双计。
        broken = asymmetryKnown && asymmetry > BROKEN_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfnebulyMark.CLAMPED
        } else {
            lastMark = ShelfnebulyMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAsymmetry(v: Float): NebulyState {
        if (stage == ShelfnebulyStage.Failed) {
            return reject()
        }
        // 判据⑥：未设波峰时系数上报被拒，快照保持 Empty。
        if (!crestsKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("非对称系数非有限值：$v")
            return state
        }
        asymmetryKnown = true

        // 判据⑤：连续同系数同峰幂等，早退不改状态。
        val idempotent = rawCrests != null && rawAsymmetry != null && rawAsymmetry == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfnebulyMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < ASYMM_MIN || v > ASYMM_MAX
        asymmetry = v.coerceIn(ASYMM_MIN, ASYMM_MAX)
        rawAsymmetry = v

        recomputeUndulation()
        broken = asymmetry > BROKEN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfnebulyMark.CLAMPED
            }
            broken -> {
                degraded = true
                stats = stats.copy(brokenCount = stats.brokenCount + 1)
                lastMark = ShelfnebulyMark.BROKEN
            }
            else -> lastMark = ShelfnebulyMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：起伏 = min(1, 波峰/40×0.6 + (1-系数)×0.4)，再钳到 [0, 1]。 */
    private fun recomputeUndulation() {
        val crestPart = crests.toFloat() / CREST_BASE * CREST_WEIGHT
        val asymmPart = (1f - asymmetry) * ASYMM_WEIGHT
        val rawUndulation = crestPart + asymmPart
        undulation = min(UNDULATION_MAX, rawUndulation.coerceIn(UNDULATION_MIN, UNDULATION_MAX))
    }

    private fun onReset(): NebulyState {
        crests = CREST_MIN
        asymmetry = 0f
        crestsKnown = false
        asymmetryKnown = false
        broken = false
        undulation = 0f
        rawCrests = null
        rawAsymmetry = null
        degraded = false
        stage = ShelfnebulyStage.Empty
        reason = null
        lastMark = ShelfnebulyMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfnebulyStage.Failed) {
            return
        }
        stage = when {
            !crestsKnown -> ShelfnebulyStage.Empty
            degraded -> ShelfnebulyStage.Degraded
            else -> ShelfnebulyStage.Ready
        }
    }

    private fun reject(): NebulyState {
        lastMark = ShelfnebulyMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfnebulyStage.Failed
        lastMark = ShelfnebulyMark.INVALID
    }

    private fun publish(): NebulyState {
        state = NebulyState(
            spec = NebulySpec(crestCount = crests, asymmetry = asymmetry),
            undulation = undulation,
            broken = broken,
        )
        return state
    }
}
