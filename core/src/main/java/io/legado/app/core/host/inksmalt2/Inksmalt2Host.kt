package io.legado.app.core.host.inksmalt2

import kotlin.math.min

/**
 * 花青墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，钴 / 灰配比钳制、
 * 成色纯度折算与夹灰粒判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、不做 IO / 日志 / 随机）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cobaltRatio 钳到 [0, 1]，越界计 clamped。
 * - ② ashRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ purity = min(1, 钴×0.7 + 灰×0.2)，钳到 [0, 1]。
 * - ④ ashRatio 严格大于 0.5 时 grainy=true（判据④）。
 * - ⑤ 连续同参幂等，计 idempotent。
 * - ⑥ Coarse / Milled / Pure / Reset 四态穷尽。
 */
class Inksmalt2Host(initial: SmaltSpec) {

    private companion object {
        /** 钴料配比下限（判据①）。 */
        const val COBALT_MIN = 0f

        /** 钴料配比上限（判据①）。 */
        const val COBALT_MAX = 1f

        /** 草木灰配比下限（判据②）。 */
        const val ASH_MIN = 0f

        /** 草木灰配比上限（判据②）。 */
        const val ASH_MAX = 1f

        /** 钴料项权重（判据③）。 */
        const val COBALT_WEIGHT = 0.7f

        /** 草木灰项权重（判据③）。 */
        const val ASH_WEIGHT = 0.2f

        /** 成色纯度上限（判据③）。 */
        const val PURITY_MAX = 1f

        /** 夹灰粒闸门：灰配比严格大于 0.5 才判 grainy（判据④）。 */
        const val GRAINY_GATE = 0.5f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: SmaltSpec = clampSpec(initial)

    /** 当前钴料配比（已钳制）。 */
    private var cobalt: Float = seed.cobaltRatio

    /** 当前草木灰配比（已钳制）。 */
    private var ash: Float = seed.ashRatio

    /** 当前成色纯度（快照回读）。 */
    private var purity: Float = computePurity(seed.cobaltRatio, seed.ashRatio)

    /** 当前夹灰粒标记（快照回读）。 */
    private var grainy: Boolean = computeGrainy(seed.ashRatio)

    /** 上一条原始钴料配比；判据⑤幂等比对。 */
    private var rawCobalt: Float? = null

    /** 上一条原始草木灰配比；判据⑤幂等比对。 */
    private var rawAsh: Float? = null

    /** 宿主显式状态：Coarse / Milled / Pure / Reset。 */
    var stage: SmaltStage = SmaltStage.Coarse
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SmaltMark = SmaltMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inksmalt2Stats = Inksmalt2Stats.Empty
        private set

    /** 当前花青墨快照（不可变，外部只读）。 */
    val state: SmaltState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inksmalt2Event): SmaltState {
        stats = stats.bump("eventTotal")
        return when (event) {
            is Inksmalt2Event.SetCobalt -> onSetCobalt(event.c)
            is Inksmalt2Event.SetAsh -> onSetAsh(event.a)
            Inksmalt2Event.Mill -> onMill()
            Inksmalt2Event.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): SmaltState = SmaltState(
        spec = SmaltSpec(cobaltRatio = cobalt, ashRatio = ash),
        purity = purity,
        grainy = grainy,
    )

    private fun onSetCobalt(c: Float): SmaltState {
        if (!c.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同钴料配比幂等，早退不改状态，避免重复累计钳制计数。
        val idempotent = rawCobalt != null && rawCobalt == c
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = SmaltMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = c < COBALT_MIN || c > COBALT_MAX
        cobalt = c.coerceIn(COBALT_MIN, COBALT_MAX)
        rawCobalt = c
        recomputePurity()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = SmaltMark.CLAMPED
        } else {
            lastMark = SmaltMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onSetAsh(a: Float): SmaltState {
        if (!a.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同草木灰配比幂等，早退不改状态。
        val idempotent = rawAsh != null && rawAsh == a
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = SmaltMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = a < ASH_MIN || a > ASH_MAX
        ash = a.coerceIn(ASH_MIN, ASH_MAX)
        rawAsh = a
        recomputePurity()
        grainy = computeGrainy(ash)
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = SmaltMark.CLAMPED
        } else {
            lastMark = SmaltMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onMill(): SmaltState {
        // 碾磨成墨：Pure 为终态口径之一，计成墨数。
        stage = SmaltStage.Pure
        lastMark = SmaltMark.PURE
        stats = stats.bump("pureCount")
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onReset(): SmaltState {
        cobalt = seed.cobaltRatio
        ash = seed.ashRatio
        purity = computePurity(cobalt, ash)
        grainy = computeGrainy(ash)
        rawCobalt = null
        rawAsh = null
        stage = SmaltStage.Reset
        lastMark = SmaltMark.PLAIN
        return snapshot()
    }

    /** 判据③：purity = min(1, 钴×0.7 + 灰×0.2)。 */
    private fun recomputePurity() {
        purity = computePurity(cobalt, ash)
    }

    /** 调参后回读状态：Pure 为粘性态，未碾磨回落 Milled。 */
    private fun refreshStageAfterParam() {
        if (stage == SmaltStage.Pure) {
            return
        }
        stage = SmaltStage.Milled
    }

    private fun invalid(): SmaltState {
        // 非有限输入进 INVALID 收口，不计 rejectedCount；拒数只记空态 / 非法下被挡回的动作。
        lastMark = SmaltMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    private fun clampSpec(spec: SmaltSpec): SmaltSpec = SmaltSpec(
        cobaltRatio = spec.cobaltRatio.coerceIn(COBALT_MIN, COBALT_MAX),
        ashRatio = spec.ashRatio.coerceIn(ASH_MIN, ASH_MAX),
    )

    private fun computePurity(c: Float, a: Float): Float =
        min(PURITY_MAX, c * COBALT_WEIGHT + a * ASH_WEIGHT)

    private fun computeGrainy(a: Float): Boolean = a > GRAINY_GATE
}
