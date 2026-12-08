package io.legado.app.core.host.shelfcorona

import kotlin.math.min

/**
 * 檐冠线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，冠高 / 齿饰钳制、
 * 轮廓度折算与冠峰判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① crownHeight 钳到 [0, 1]，越界计 clamped。
 * - ② dentilCount 钳到 [0, 20]，越界计 clamped。
 * - ③ silhouette = min(1, 冠高×0.75 + 齿饰×0.012)，钳到 [0, 1]。
 * - ④ Rise 后 silhouette 严格 > 0.7 入 Crowned，否则留 Rising。
 * - ⑤ 连续同参幂等，计 idempotent。
 * - ⑥ Flat / Rising / Crowned / Reset 四态穷尽。
 */
class ShelfcoronaHost(initial: CoronaSpec) {

    private companion object {
        /** 冠高下限（判据①）。 */
        const val CROWN_MIN = 0f

        /** 冠高上限（判据①）。 */
        const val CROWN_MAX = 1f

        /** 齿饰个数下限（判据②）。 */
        const val DENTIL_MIN = 0

        /** 齿饰个数上限（判据②）。 */
        const val DENTIL_MAX = 20

        /** 冠高项权重（判据③）。 */
        const val CROWN_WEIGHT = 0.75f

        /** 齿饰项权重（判据③）。 */
        const val DENTIL_WEIGHT = 0.012f

        /** 轮廓度上限（判据③）。 */
        const val SILHOUETTE_MAX = 1f

        /** 冠峰闸门：轮廓度严格大于 0.7 才入 Crowned（判据④）。 */
        const val CROWN_GATE = 0.7f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: CoronaSpec = clampSpec(initial)

    /** 当前冠高（已钳制）。 */
    private var crown: Float = seed.crownHeight

    /** 当前齿饰个数（已钳制）。 */
    private var dentils: Int = seed.dentilCount

    /** 当前轮廓度（快照回读）。 */
    private var silhouette: Float = computeSilhouette(seed.crownHeight, seed.dentilCount)

    /** 上一条原始冠高；判据⑤幂等比对。 */
    private var rawCrown: Float? = null

    /** 上一条原始齿饰；判据⑤幂等比对。 */
    private var rawDentils: Int? = null

    /** 是否已完成过一次 Rise；判据⑤重复 Rise 幂等比对。 */
    private var risen: Boolean = false

    /** 宿主显式状态：Flat / Rising / Crowned / Reset。 */
    var stage: CoronaStage = CoronaStage.Flat
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CoronaMark = CoronaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfcoronaStats = ShelfcoronaStats.Empty
        private set

    /** 当前檐冠快照（不可变，外部只读）。 */
    val state: CoronaState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfcoronaEvent): CoronaState {
        stats = stats.bump("eventTotal")
        return when (event) {
            is ShelfcoronaEvent.SetCrown -> onSetCrown(event.h)
            is ShelfcoronaEvent.SetDentils -> onSetDentils(event.n)
            ShelfcoronaEvent.Rise -> onRise()
            ShelfcoronaEvent.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): CoronaState = CoronaState(
        spec = CoronaSpec(crownHeight = crown, dentilCount = dentils),
        silhouette = silhouette,
        dentils = dentils,
    )

    private fun onSetCrown(h: Float): CoronaState {
        if (!h.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同冠高幂等，早退不改状态，避免重复累计钳制计数。
        val idempotent = rawCrown != null && rawCrown == h
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = CoronaMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = h < CROWN_MIN || h > CROWN_MAX
        crown = h.coerceIn(CROWN_MIN, CROWN_MAX)
        rawCrown = h
        recomputeSilhouette()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = CoronaMark.CLAMPED
        } else {
            lastMark = CoronaMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onSetDentils(n: Int): CoronaState {
        // 判据⑤：连续同齿饰幂等，早退不改状态。
        val idempotent = rawDentils != null && rawDentils == n
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = CoronaMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = n < DENTIL_MIN || n > DENTIL_MAX
        dentils = n.coerceIn(DENTIL_MIN, DENTIL_MAX)
        rawDentils = n
        recomputeSilhouette()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = CoronaMark.CLAMPED
        } else {
            lastMark = CoronaMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onRise(): CoronaState {
        // 判据⑤：已起过线再 Rise 幂等，状态未改。
        if (risen) {
            stats = stats.bump("idempotentCount")
            lastMark = CoronaMark.IDEMPOTENT
            return snapshot()
        }
        risen = true
        if (silhouette > CROWN_GATE) {
            stage = CoronaStage.Crowned
            lastMark = CoronaMark.CROWNED
            stats = stats.bump("crownedCount")
        } else {
            stage = CoronaStage.Rising
            lastMark = CoronaMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onReset(): CoronaState {
        crown = seed.crownHeight
        dentils = seed.dentilCount
        silhouette = computeSilhouette(crown, dentils)
        rawCrown = null
        rawDentils = null
        risen = false
        stage = CoronaStage.Reset
        lastMark = CoronaMark.PLAIN
        return snapshot()
    }

    /** 判据③：silhouette = min(1, 冠高×0.75 + 齿饰×0.012)。 */
    private fun recomputeSilhouette() {
        silhouette = computeSilhouette(crown, dentils)
    }

    /** 调参后回读状态：Crowned 为粘性态，未达峰回落 Rising。 */
    private fun refreshStageAfterParam() {
        if (stage == CoronaStage.Crowned) {
            return
        }
        stage = CoronaStage.Rising
    }

    private fun invalid(): CoronaState {
        // 非有限输入进 INVALID 收口，不计 rejectedCount；拒数只记空态 / 非法下被挡回的动作。
        lastMark = CoronaMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    private fun clampSpec(spec: CoronaSpec): CoronaSpec = CoronaSpec(
        crownHeight = spec.crownHeight.coerceIn(CROWN_MIN, CROWN_MAX),
        dentilCount = spec.dentilCount.coerceIn(DENTIL_MIN, DENTIL_MAX),
    )

    private fun computeSilhouette(c: Float, d: Int): Float =
        min(SILHOUETTE_MAX, c * CROWN_WEIGHT + d * DENTIL_WEIGHT)
}
