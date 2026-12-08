package io.legado.app.core.host.inkorpiment2

import kotlin.math.min

/**
 * 雌黄墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，硫比 / 胶比钳制、
 * 光泽折算与光泽达成判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、不做 IO / 日志 / 随机）。
 *
 * 迁移要点（对应派单判据）：
 * - ① sulfurRatio 钳到 [0, 1]，越界计 clamped。
 * - ② glueRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ luster = min(1, 硫比×0.65 + 胶比×0.25)，钳到 [0, 1]。
 * - ④ sulfurRatio > 0.7 → toxic = true（严格不等号，等于 0.7 为假）。
 * - ⑤ 连续同参幂等，计 idempotent。
 * - ⑥ Dull / Polished / Lustrous / Reset 四态穷尽。
 */
class Inkorpiment2Host(initial: OrpimentSpec) {

    private companion object {
        /** 硫比下限（判据①）。 */
        const val SULFUR_MIN = 0f

        /** 硫比上限（判据①）。 */
        const val SULFUR_MAX = 1f

        /** 胶比下限（判据②）。 */
        const val GLUE_MIN = 0f

        /** 胶比上限（判据②）。 */
        const val GLUE_MAX = 1f

        /** 硫比项权重（判据③）。 */
        const val SULFUR_WEIGHT = 0.65f

        /** 胶比项权重（判据③）。 */
        const val GLUE_WEIGHT = 0.25f

        /** 光泽上限（判据③）。 */
        const val LUSTER_MAX = 1f

        /** 毒性闸门：硫比严格大于此值置 toxic（判据④）。 */
        const val TOXIC_GATE = 0.7f

        /** 光泽达成闸门：研磨后光泽严格大于此值入 Lustrous（规格未给阈值，取 0.7 口径）。 */
        const val LUSTER_GATE = 0.7f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: OrpimentSpec = clampSpec(initial)

    /** 当前硫比（已钳制）。 */
    private var sulfur: Float = seed.sulfurRatio

    /** 当前胶比（已钳制）。 */
    private var glue: Float = seed.glueRatio

    /** 当前墨色光泽（快照回读）。 */
    private var luster: Float = computeLuster(seed.sulfurRatio, seed.glueRatio)

    /** 当前毒性标记（快照回读）。 */
    private var toxic: Boolean = seed.sulfurRatio > TOXIC_GATE

    /** 上一条原始硫比；判据⑤幂等比对。 */
    private var rawSulfur: Float? = null

    /** 上一条原始胶比；判据⑤幂等比对。 */
    private var rawGlue: Float? = null

    /** 宿主显式状态：Dull / Polished / Lustrous / Reset。 */
    var stage: OrpimentStage = OrpimentStage.Dull
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: OrpimentMark = OrpimentMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkorpiment2Stats = Inkorpiment2Stats.Empty
        private set

    /** 当前雌黄墨快照（不可变，外部只读）。 */
    val state: OrpimentState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkorpiment2Event): OrpimentState {
        stats = stats.bump("eventTotal")
        return when (event) {
            is Inkorpiment2Event.SetSulfur -> onSetSulfur(event.s)
            is Inkorpiment2Event.SetGlue -> onSetGlue(event.g)
            Inkorpiment2Event.Polish -> onPolish()
            Inkorpiment2Event.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): OrpimentState = OrpimentState(
        spec = OrpimentSpec(sulfurRatio = sulfur, glueRatio = glue),
        luster = luster,
        toxic = toxic,
    )

    private fun onSetSulfur(s: Float): OrpimentState {
        if (!s.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同硫比幂等，早退不改状态，避免重复累计钳制计数。
        val idempotent = rawSulfur != null && rawSulfur == s
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = OrpimentMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = s < SULFUR_MIN || s > SULFUR_MAX
        sulfur = s.coerceIn(SULFUR_MIN, SULFUR_MAX)
        rawSulfur = s
        recompute()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = OrpimentMark.CLAMPED
        } else {
            lastMark = OrpimentMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onSetGlue(g: Float): OrpimentState {
        if (!g.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同胶比幂等，早退不改状态。
        val idempotent = rawGlue != null && rawGlue == g
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = OrpimentMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = g < GLUE_MIN || g > GLUE_MAX
        glue = g.coerceIn(GLUE_MIN, GLUE_MAX)
        rawGlue = g
        recompute()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = OrpimentMark.CLAMPED
        } else {
            lastMark = OrpimentMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onPolish(): OrpimentState {
        // 光泽达成：研磨一次回读光泽，严格大于闸门即入 Lustrous。
        recompute()
        if (luster > LUSTER_GATE) {
            stage = OrpimentStage.Lustrous
            lastMark = OrpimentMark.LUSTROUS
            stats = stats.bump("lustrousCount")
        } else {
            stage = OrpimentStage.Polished
            lastMark = OrpimentMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onReset(): OrpimentState {
        sulfur = seed.sulfurRatio
        glue = seed.glueRatio
        luster = computeLuster(sulfur, glue)
        toxic = seed.sulfurRatio > TOXIC_GATE
        rawSulfur = null
        rawGlue = null
        stage = OrpimentStage.Reset
        lastMark = OrpimentMark.PLAIN
        return snapshot()
    }

    /** 判据③：luster = min(1, 硫比×0.65 + 胶比×0.25)；判据④：toxic 随硫比重算。 */
    private fun recompute() {
        luster = computeLuster(sulfur, glue)
        toxic = sulfur > TOXIC_GATE
    }

    /** 调参后回读状态：Lustrous 为粘性态，未达光泽回落 Polished。 */
    private fun refreshStageAfterParam() {
        if (stage == OrpimentStage.Lustrous) {
            return
        }
        stage = OrpimentStage.Polished
    }

    private fun invalid(): OrpimentState {
        // 非有限输入进 INVALID 收口，不改快照、不计 rejectedCount；拒数只记空态 / 非法下被挡回的动作。
        lastMark = OrpimentMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    private fun clampSpec(spec: OrpimentSpec): OrpimentSpec = OrpimentSpec(
        sulfurRatio = spec.sulfurRatio.coerceIn(SULFUR_MIN, SULFUR_MAX),
        glueRatio = spec.glueRatio.coerceIn(GLUE_MIN, GLUE_MAX),
    )

    private fun computeLuster(s: Float, g: Float): Float =
        min(LUSTER_MAX, s * SULFUR_WEIGHT + g * GLUE_WEIGHT)
}
