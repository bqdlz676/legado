package io.legado.app.core.host.readingpantheon

import kotlin.math.min

/**
 * 阅读诸贤圆厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，壁龛钳制、
 * 庄重折算与失衡判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① nicheCount 钳到 [4, 32]，越界计 clamped。
 * - ② oculusDiameterMm 钳到 [400, 4000]，越界计 clamped。
 * - ③ grandeur = min(1, 壁龛/32×0.5 + 口径/4000×0.5)，钳到 [0, 1]。
 * - ④ 口径 > 3000 且壁龛 < 8 时 unbalanced=true，计 unbalanced。
 * - ⑤ 同壁龛同口径幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / unbalanced）/ Empty（未设壁龛）/ Failed。
 */
class ReadingpantheonHost {

    private companion object {
        /** 壁龛数下限（判据①）。 */
        const val NICHE_MIN = 4

        /** 壁龛数上限（判据①）。 */
        const val NICHE_MAX = 32

        /** 口径下限（判据②）。 */
        const val OCULUS_MIN = 400f

        /** 口径上限（判据②）。 */
        const val OCULUS_MAX = 4000f

        /** 壁龛折算分母：满庄重对应 32 壁龛（判据③）。 */
        const val NICHE_BASE = 32f

        /** 口径折算分母：满庄重对应 4000mm 口径（判据③）。 */
        const val OCULUS_BASE = 4000f

        /** 壁龛权重（判据③）。 */
        const val NICHE_WEIGHT = 0.5f

        /** 口径权重（判据③）。 */
        const val OCULUS_WEIGHT = 0.5f

        /** 庄重归一上限（判据③）。 */
        const val GRANDEUR_MAX = 1f

        /** 失衡口径阈值：口径严格大于该值才可能失衡（判据④）。 */
        const val OCULUS_BIG = 3000f

        /** 失衡壁龛阈值：壁龛严格少于该值才可能失衡（判据④）。 */
        const val NICHE_FEW = 8
    }

    /** 当前圆厅快照（不可变，外部只读）。 */
    var state: PantheonState = PantheonState(
        spec = PantheonSpec(nicheCount = 0, oculusDiameterMm = 0f),
        grandeur = 0f,
        unbalanced = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingpantheonStage = ReadingpantheonStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingpantheonMark = ReadingpantheonMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingpantheonStats = ReadingpantheonStats.Empty
        private set

    /** 当前壁龛数（已钳制）。 */
    private var nicheCount: Int = 0

    /** 当前顶光口径（已钳制）。 */
    private var oculusMm: Float = 0f

    /** 是否已设壁龛数（判据⑥ Empty 口径）。 */
    private var nichesKnown: Boolean = false

    /** 是否已设口径；未上报前失衡标记不触发，避免 0 口径误报。 */
    private var oculusKnown: Boolean = false

    /** 当前失衡标记（快照回读）。 */
    private var unbalanced: Boolean = false

    /** 当前庄重值（快照回读）。 */
    private var grandeur: Float = 0f

    /** 上一条原始壁龛数；用于判据⑤幂等比对。 */
    private var rawNiches: Int? = null

    /** 上一条原始口径；用于判据⑤幂等比对。 */
    private var rawOculus: Float? = null

    /** 降级置位：发生过 clamped / unbalanced 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingpantheonEvent): PantheonState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingpantheonEvent.SetNiches -> onSetNiches(event.n)
            is ReadingpantheonEvent.SetOculus -> onSetOculus(event.d)
            ReadingpantheonEvent.Reset -> onReset()
        }
    }

    private fun onSetNiches(n: Int): PantheonState {
        if (stage == ReadingpantheonStage.Failed) {
            return reject()
        }
        nichesKnown = true

        // 判据⑤：连续同壁龛同口径幂等，早退不改状态，避免重复累加失衡 / 钳制计数。
        val idempotent = rawNiches != null && rawNiches == n && rawOculus != null && rawOculus == oculusMm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpantheonMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < NICHE_MIN || n > NICHE_MAX
        nicheCount = n.coerceIn(NICHE_MIN, NICHE_MAX)
        rawNiches = n
        rawOculus = oculusMm

        recomputeGrandeur()
        val wasUnbalanced = unbalanced
        unbalanced = oculusKnown && oculusMm > OCULUS_BIG && nicheCount < NICHE_FEW
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingpantheonMark.CLAMPED
            }
            unbalanced && !wasUnbalanced -> {
                degraded = true
                stats = stats.copy(unbalancedCount = stats.unbalancedCount + 1)
                lastMark = ReadingpantheonMark.UNBALANCED
            }
            unbalanced -> {
                degraded = true
                lastMark = ReadingpantheonMark.UNBALANCED
            }
            else -> lastMark = ReadingpantheonMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetOculus(d: Float): PantheonState {
        if (stage == ReadingpantheonStage.Failed) {
            return reject()
        }
        // 判据⑥：未设壁龛数时口径上报被拒，快照保持 Empty。
        if (!nichesKnown) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("顶光口径非有限值：$d")
            return state
        }

        // 判据⑤：连续同口径同壁龛幂等，早退不改状态。
        val idempotent = rawNiches != null && rawOculus != null && rawOculus == d
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpantheonMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < OCULUS_MIN || d > OCULUS_MAX
        oculusMm = d.coerceIn(OCULUS_MIN, OCULUS_MAX)
        oculusKnown = true
        rawOculus = d

        recomputeGrandeur()
        val wasUnbalanced = unbalanced
        unbalanced = oculusMm > OCULUS_BIG && nicheCount < NICHE_FEW
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingpantheonMark.CLAMPED
            }
            unbalanced && !wasUnbalanced -> {
                degraded = true
                stats = stats.copy(unbalancedCount = stats.unbalancedCount + 1)
                lastMark = ReadingpantheonMark.UNBALANCED
            }
            unbalanced -> {
                degraded = true
                lastMark = ReadingpantheonMark.UNBALANCED
            }
            else -> lastMark = ReadingpantheonMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PantheonState {
        nicheCount = 0
        oculusMm = 0f
        nichesKnown = false
        oculusKnown = false
        unbalanced = false
        grandeur = 0f
        rawNiches = null
        rawOculus = null
        degraded = false
        stage = ReadingpantheonStage.Empty
        reason = null
        lastMark = ReadingpantheonMark.PLAIN
        return publish()
    }

    /** 判据③：庄重 = min(1, 壁龛/32×0.5 + 口径/4000×0.5)，再钳到 [0, 1]。 */
    private fun recomputeGrandeur() {
        val nicheRatio = nicheCount.toFloat() / NICHE_BASE
        val oculusRatio = oculusMm / OCULUS_BASE
        val raw = nicheRatio * NICHE_WEIGHT + oculusRatio * OCULUS_WEIGHT
        grandeur = min(GRANDEUR_MAX, raw.coerceIn(0f, GRANDEUR_MAX))
    }

    private fun refreshStage() {
        if (stage == ReadingpantheonStage.Failed) {
            return
        }
        stage = when {
            !nichesKnown -> ReadingpantheonStage.Empty
            degraded -> ReadingpantheonStage.Degraded
            else -> ReadingpantheonStage.Ready
        }
    }

    private fun reject(): PantheonState {
        lastMark = ReadingpantheonMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // INVALID 收口独立于拒数：非有限输入进 Failed，不计 rejectedCount，待 Reset 或接线侧复位。
        reason = reasonText
        stage = ReadingpantheonStage.Failed
        lastMark = ReadingpantheonMark.INVALID
    }

    private fun publish(): PantheonState {
        state = PantheonState(
            spec = PantheonSpec(nicheCount = nicheCount, oculusDiameterMm = oculusMm),
            grandeur = grandeur,
            unbalanced = unbalanced,
        )
        return state
    }
}
