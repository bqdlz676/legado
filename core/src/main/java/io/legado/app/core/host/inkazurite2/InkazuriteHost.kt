package io.legado.app.core.host.inkazurite2

import kotlin.math.min

/**
 * 石青墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，细度 / 胶料钳制、
 * 饱和度折算与鲜妍判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① grindRatio 钳到 [0, 1]，越界计 clamped。
 * - ② glueRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ saturation = min(1, 细度×0.6 + 胶料×0.35)，钳到 [0, 1]。
 * - ④ glueRatio 严格小于 0.2 判 settled=false，否则 settled=true。
 * - ⑤ 连续同参幂等，计 idempotent。
 * - ⑥ Raw / Ground / Vivid / Reset 四态穷尽。
 */
class InkazuriteHost(initial: AzuriteSpec) {

    private companion object {
        /** 细度下限（判据①）。 */
        const val GRIND_MIN = 0f

        /** 细度上限（判据①）。 */
        const val GRIND_MAX = 1f

        /** 胶料下限（判据②）。 */
        const val GLUE_MIN = 0f

        /** 胶料上限（判据②）。 */
        const val GLUE_MAX = 1f

        /** 细度项权重（判据③）。 */
        const val GRIND_WEIGHT = 0.6f

        /** 胶料项权重（判据③）。 */
        const val GLUE_WEIGHT = 0.35f

        /** 饱和度上限（判据③）。 */
        const val SATURATION_MAX = 1f

        /** 落胶稳定闸门：胶料配比严格小于 0.2 未落稳（判据④）。 */
        const val SETTLED_GLUE_GATE = 0.2f

        /** 鲜妍闸门：饱和度严格大于 0.7 入 Vivid（类比判据④）。 */
        const val VIVID_GATE = 0.7f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: AzuriteSpec = clampSpec(initial)

    /** 当前研磨细度（已钳制）。 */
    private var grind: Float = seed.grindRatio

    /** 当前胶料配比（已钳制）。 */
    private var glue: Float = seed.glueRatio

    /** 当前饱和度（快照回读）。 */
    private var saturation: Float = computeSaturation(seed.grindRatio, seed.glueRatio)

    /** 当前落胶稳定标记（快照回读）。 */
    private var settled: Boolean = seed.glueRatio >= SETTLED_GLUE_GATE

    /** 上一条原始细度；判据⑤幂等比对。 */
    private var rawGrind: Float? = null

    /** 上一条原始胶料；判据⑤幂等比对。 */
    private var rawGlue: Float? = null

    /** 是否已完成过一次 Settle；判据⑤重复 Settle 幂等比对。 */
    private var settledOnce: Boolean = false

    /** 宿主显式状态：Raw / Ground / Vivid / Reset。 */
    var stage: AzuriteStage = AzuriteStage.Raw
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: AzuriteMark = AzuriteMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkazuriteStats = InkazuriteStats.Empty
        private set

    /** 当前石青墨快照（不可变，外部只读）。 */
    val state: AzuriteState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkazuriteEvent): AzuriteState {
        stats = stats.bump("eventTotal")
        return when (event) {
            is InkazuriteEvent.SetGrind -> onSetGrind(event.g)
            is InkazuriteEvent.SetGlue -> onSetGlue(event.l)
            InkazuriteEvent.Settle -> onSettle()
            InkazuriteEvent.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): AzuriteState = AzuriteState(
        spec = AzuriteSpec(grindRatio = grind, glueRatio = glue),
        saturation = saturation,
        settled = settled,
    )

    private fun onSetGrind(g: Float): AzuriteState {
        if (!g.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同细度幂等，早退不改状态，避免重复累计钳制计数。
        val idempotent = rawGrind != null && rawGrind == g
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = AzuriteMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = g < GRIND_MIN || g > GRIND_MAX
        grind = g.coerceIn(GRIND_MIN, GRIND_MAX)
        rawGrind = g
        recompute()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = AzuriteMark.CLAMPED
        } else {
            lastMark = AzuriteMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onSetGlue(l: Float): AzuriteState {
        if (!l.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同胶料幂等，早退不改状态。
        val idempotent = rawGlue != null && rawGlue == l
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = AzuriteMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = l < GLUE_MIN || l > GLUE_MAX
        glue = l.coerceIn(GLUE_MIN, GLUE_MAX)
        rawGlue = l
        recompute()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = AzuriteMark.CLAMPED
        } else {
            lastMark = AzuriteMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onSettle(): AzuriteState {
        // 判据⑤：已落过胶再 Settle 幂等，状态未改。
        if (settledOnce) {
            stats = stats.bump("idempotentCount")
            lastMark = AzuriteMark.IDEMPOTENT
            return snapshot()
        }
        settledOnce = true
        if (saturation > VIVID_GATE) {
            stage = AzuriteStage.Vivid
            lastMark = AzuriteMark.VIVID
            stats = stats.bump("vividCount")
        } else {
            stage = AzuriteStage.Ground
            lastMark = AzuriteMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onReset(): AzuriteState {
        grind = seed.grindRatio
        glue = seed.glueRatio
        saturation = computeSaturation(grind, glue)
        settled = glue >= SETTLED_GLUE_GATE
        rawGrind = null
        rawGlue = null
        settledOnce = false
        stage = AzuriteStage.Reset
        lastMark = AzuriteMark.PLAIN
        return snapshot()
    }

    /** 判据③：saturation = min(1, 细度×0.6 + 胶料×0.35)；判据④：settled 随胶料回读。 */
    private fun recompute() {
        saturation = computeSaturation(grind, glue)
        settled = glue >= SETTLED_GLUE_GATE
    }

    /** 调参后回读状态：Vivid 为粘性态，未臻妍回落 Ground。 */
    private fun refreshStageAfterParam() {
        if (stage == AzuriteStage.Vivid) {
            return
        }
        stage = AzuriteStage.Ground
    }

    private fun invalid(): AzuriteState {
        // 非有限输入进 INVALID 收口，不计 rejectedCount；拒数只记空态 / 非法下被挡回的动作。
        lastMark = AzuriteMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    private fun clampSpec(spec: AzuriteSpec): AzuriteSpec = AzuriteSpec(
        grindRatio = spec.grindRatio.coerceIn(GRIND_MIN, GRIND_MAX),
        glueRatio = spec.glueRatio.coerceIn(GLUE_MIN, GLUE_MAX),
    )

    private fun computeSaturation(g: Float, l: Float): Float =
        min(SATURATION_MAX, g * GRIND_WEIGHT + l * GLUE_WEIGHT)
}
