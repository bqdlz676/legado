package io.legado.app.core.host.shelfanthemion2

/**
 * 棕叶饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，叶幅 / 瓣数钳制、
 * 绽放度折算与绽放达成判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、不做 IO / 日志 / 随机）。
 *
 * 迁移要点（对应派单判据）：
 * - ① leafSpan 钳到 [0, 1]，越界计 clamped。
 * - ② petalCount 钳到 [1, 16]，越界计 clamped。
 * - ③ bloom = min(1, 叶幅×0.8 + 瓣数×0.015)，钳到 [0, 1]。
 * - ④ Unfold 后 bloom > 0.75 入 Bloomed（判据④）。
 * - ⑤ 连续同参幂等，计 idempotent。
 * - ⑥ Bud / Unfolding / Bloomed / Reset 四态穷尽。
 */
class Shelfanthemion2Host(initial: AnthemionSpec) {

    private companion object {
        /** 叶幅下限（判据①）。 */
        const val SPAN_MIN = 0f

        /** 叶幅上限（判据①）。 */
        const val SPAN_MAX = 1f

        /** 瓣数下限（判据②）。 */
        const val PETAL_MIN = 1

        /** 瓣数上限（判据②）。 */
        const val PETAL_MAX = 16

        /** 叶幅项权重（判据③）。 */
        const val SPAN_WEIGHT = 0.8f

        /** 瓣数项权重（判据③）。 */
        const val PETAL_WEIGHT = 0.015f

        /** 绽放度上限（判据③）。 */
        const val BLOOM_MAX = 1f

        /** 绽放达成闸门：bloom 严格大于此值入 Bloomed（判据④）。 */
        const val BLOOM_GATE = 0.75f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: AnthemionSpec = clampSpec(initial)

    /** 当前叶幅（已钳制）。 */
    private var span: Float = seed.leafSpan

    /** 当前瓣数（已钳制）。 */
    private var petals: Int = seed.petalCount

    /** 当前绽放度（快照回读）。 */
    private var bloom: Float = computeBloom(seed.leafSpan, seed.petalCount)

    /** 上一条原始叶幅；判据⑤幂等比对。 */
    private var rawSpan: Float? = null

    /** 上一条原始瓣数；判据⑤幂等比对。 */
    private var rawPetals: Int? = null

    /** 宿主显式状态：Bud / Unfolding / Bloomed / Reset。 */
    var stage: AnthemionStage = AnthemionStage.Bud
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: AnthemionMark = AnthemionMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfanthemion2Stats = Shelfanthemion2Stats.Empty
        private set

    /** 当前棕叶饰快照（不可变，外部只读）。 */
    val state: AnthemionState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfanthemion2Event): AnthemionState {
        stats = stats.bump("eventTotal")
        return when (event) {
            is Shelfanthemion2Event.SetSpan -> onSetSpan(event.s)
            is Shelfanthemion2Event.SetPetals -> onSetPetals(event.n)
            Shelfanthemion2Event.Unfold -> onUnfold()
            Shelfanthemion2Event.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): AnthemionState = AnthemionState(
        spec = AnthemionSpec(leafSpan = span, petalCount = petals),
        bloom = bloom,
        petals = petals,
    )

    private fun onSetSpan(s: Float): AnthemionState {
        if (!s.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同叶幅幂等，早退不改状态，避免重复累计钳制计数。
        val idempotent = rawSpan != null && rawSpan == s
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = AnthemionMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = s < SPAN_MIN || s > SPAN_MAX
        span = s.coerceIn(SPAN_MIN, SPAN_MAX)
        rawSpan = s
        recomputeBloom()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = AnthemionMark.CLAMPED
        } else {
            lastMark = AnthemionMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onSetPetals(n: Int): AnthemionState {
        // 判据⑤：连续同瓣数幂等，早退不改状态。
        val idempotent = rawPetals != null && rawPetals == n
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = AnthemionMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = n < PETAL_MIN || n > PETAL_MAX
        petals = n.coerceIn(PETAL_MIN, PETAL_MAX)
        rawPetals = n
        recomputeBloom()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = AnthemionMark.CLAMPED
        } else {
            lastMark = AnthemionMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onUnfold(): AnthemionState {
        // 判据④：展开一次回读绽放度，严格大于闸门即绽放达成。
        recomputeBloom()
        if (bloom > BLOOM_GATE) {
            stage = AnthemionStage.Bloomed
            lastMark = AnthemionMark.BLOOMED
            stats = stats.bump("bloomedCount")
        } else {
            stage = AnthemionStage.Unfolding
            lastMark = AnthemionMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onReset(): AnthemionState {
        span = seed.leafSpan
        petals = seed.petalCount
        bloom = computeBloom(span, petals)
        rawSpan = null
        rawPetals = null
        stage = AnthemionStage.Reset
        lastMark = AnthemionMark.PLAIN
        return snapshot()
    }

    /** 判据③：bloom = min(1, 叶幅×0.8 + 瓣数×0.015)。 */
    private fun recomputeBloom() {
        bloom = computeBloom(span, petals)
    }

    /** 调参后回读状态：Bloomed 为粘性态，未达绽放回落 Unfolding。 */
    private fun refreshStageAfterParam() {
        if (stage == AnthemionStage.Bloomed) {
            return
        }
        stage = AnthemionStage.Unfolding
    }

    private fun invalid(): AnthemionState {
        // 非有限输入进 INVALID 收口，不改快照、不计 rejectedCount；拒数只记空态 / 非法下被挡回的动作。
        lastMark = AnthemionMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    private fun clampSpec(spec: AnthemionSpec): AnthemionSpec = AnthemionSpec(
        leafSpan = spec.leafSpan.coerceIn(SPAN_MIN, SPAN_MAX),
        petalCount = spec.petalCount.coerceIn(PETAL_MIN, PETAL_MAX),
    )

    private fun computeBloom(s: Float, p: Int): Float =
        minOf(BLOOM_MAX, s * SPAN_WEIGHT + p * PETAL_WEIGHT)
}
