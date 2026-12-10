package io.legado.app.core.host.inkmalachite2

import kotlin.math.min

/**
 * 石绿墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，碎料比 / 胶结比钳制、
 * 石绿层次折算与结饼判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、不做 IO / 日志 / 随机）。
 *
 * 迁移要点（对应派单判据）：
 * - ① crushRatio 钳到 [0, 1]，越界计 clamped。
 * - ② binderRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ verdure = min(1, 碎料比×0.62 + 胶结比×0.3)，钳到 [0, 1]。
 * - ④ binderRatio < 0.15 恒 caked=false；达标结饼才入 Vivid（判据④）。
 * - ⑤ 连续同参幂等，计 idempotent。
 * - ⑥ Lumpy / Crushed / Vivid / Reset 四态穷尽。
 */
class Inkmalachite2Host(initial: MalachiteSpec) {

    private companion object {
        /** 碎料比下限（判据①）。 */
        const val CRUSH_MIN = 0f

        /** 碎料比上限（判据①）。 */
        const val CRUSH_MAX = 1f

        /** 胶结比下限（判据②）。 */
        const val BINDER_MIN = 0f

        /** 胶结比上限（判据②）。 */
        const val BINDER_MAX = 1f

        /** 碎料比项权重（判据③）。 */
        const val CRUSH_WEIGHT = 0.62f

        /** 胶结比项权重（判据③）。 */
        const val BINDER_WEIGHT = 0.3f

        /** 石绿层次上限（判据③）。 */
        const val VERDURE_MAX = 1f

        /** 结饼闸门（判据④）：胶结比严格低于此值不可结饼。 */
        const val BINDER_GATE = 0.15f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: MalachiteSpec = clampSpec(initial)

    /** 当前碎料比（已钳制）。 */
    private var crushRatio: Float = seed.crushRatio

    /** 当前胶结比（已钳制）。 */
    private var binderRatio: Float = seed.binderRatio

    /** 当前是否结饼（判据④回读）；新鲜态恒未结饼，结饼只由 Cake 促成。 */
    private var caked: Boolean = false

    /** 当前石绿层次（快照回读）。 */
    private var verdure: Float = computeVerdure(seed.crushRatio, seed.binderRatio)

    /** 上一条原始碎料比；判据⑤幂等比对。 */
    private var rawCrush: Float? = null

    /** 上一条原始胶结比；判据⑤幂等比对。 */
    private var rawBinder: Float? = null

    /** 宿主显式状态：Lumpy / Crushed / Vivid / Reset。 */
    var stage: MalachiteStage = MalachiteStage.Lumpy
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: MalachiteMark = MalachiteMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkmalachite2Stats = Inkmalachite2Stats.Empty
        private set

    /** 当前石绿快照（不可变，外部只读）。 */
    val state: MalachiteState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: MalachiteEvent): MalachiteState {
        stats = stats.bump("eventTotal")
        return when (event) {
            is MalachiteEvent.SetCrush -> onSetCrush(event.c)
            is MalachiteEvent.SetBinder -> onSetBinder(event.b)
            MalachiteEvent.Cake -> onCake()
            MalachiteEvent.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): MalachiteState = MalachiteState(
        spec = MalachiteSpec(crushRatio = crushRatio, binderRatio = binderRatio),
        verdure = verdure,
        caked = caked,
    )

    private fun onSetCrush(c: Float): MalachiteState {
        if (!c.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同碎料比幂等，早退不改状态，避免重复累计钳制计数。
        val idempotent = rawCrush != null && rawCrush == c
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = MalachiteMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = c < CRUSH_MIN || c > CRUSH_MAX
        crushRatio = c.coerceIn(CRUSH_MIN, CRUSH_MAX)
        rawCrush = c
        recomputeVerdure()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = MalachiteMark.CLAMPED
        } else {
            lastMark = MalachiteMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onSetBinder(b: Float): MalachiteState {
        if (!b.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同胶结比幂等，早退不改状态。
        val idempotent = rawBinder != null && rawBinder == b
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = MalachiteMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = b < BINDER_MIN || b > BINDER_MAX
        binderRatio = b.coerceIn(BINDER_MIN, BINDER_MAX)
        rawBinder = b
        recomputeVerdure()
        // 判据④：胶结比 < 0.15 恒 caked=false；高于闸门不自动结饼，仍待 Cake。
        if (binderRatio < BINDER_GATE) {
            caked = false
        }
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = MalachiteMark.CLAMPED
        } else {
            lastMark = MalachiteMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onCake(): MalachiteState {
        // 判据④：胶结比低于闸门结饼被挡回，caked 保持 false，不计成功。
        if (binderRatio < BINDER_GATE) {
            caked = false
            lastMark = MalachiteMark.REJECTED
            stats = stats.bump("rejectedCount")
            return snapshot()
        }
        caked = true
        stage = MalachiteStage.Vivid
        lastMark = MalachiteMark.VIVID
        stats = stats.bump("vividCount")
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onReset(): MalachiteState {
        crushRatio = seed.crushRatio
        binderRatio = seed.binderRatio
        caked = false
        verdure = computeVerdure(crushRatio, binderRatio)
        rawCrush = null
        rawBinder = null
        stage = MalachiteStage.Reset
        lastMark = MalachiteMark.PLAIN
        return snapshot()
    }

    /** 判据③：verdure = min(1, 碎料比×0.62 + 胶结比×0.3)。 */
    private fun recomputeVerdure() {
        verdure = computeVerdure(crushRatio, binderRatio)
    }

    /** 调参后回读状态：Vivid 为粘性态，caked 翻 false 即回落 Crushed。 */
    private fun refreshStageAfterParam() {
        if (stage == MalachiteStage.Vivid && caked) {
            return
        }
        stage = MalachiteStage.Crushed
    }

    private fun invalid(): MalachiteState {
        // 非有限输入进 INVALID 收口，不计 rejectedCount；拒数只记胶薄闸门下被挡回的结饼。
        lastMark = MalachiteMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    private fun clampSpec(spec: MalachiteSpec): MalachiteSpec = MalachiteSpec(
        crushRatio = spec.crushRatio.coerceIn(CRUSH_MIN, CRUSH_MAX),
        binderRatio = spec.binderRatio.coerceIn(BINDER_MIN, BINDER_MAX),
    )

    private fun computeVerdure(crush: Float, binder: Float): Float =
        min(VERDURE_MAX, crush * CRUSH_WEIGHT + binder * BINDER_WEIGHT)
}
