package io.legado.app.core.host.inksepia2

import kotlin.math.min

/**
 * 乌贼墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，提取率 / 盐料钳制、
 * 浓度折算与固定判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、无协程 / IO / 日志 / 时间 / 随机）。
 *
 * 迁移要点（对应派单判据）：
 * - ① extractRatio ∈ [0, 1]，越界事件钳回区间并计 clamped。
 * - ② saltRatio ∈ [0, 1]，越界事件钳回区间并计 clamped。
 * - ③ density = min(1, extract×0.8 + salt×0.18)，钳到 [0, 1]。
 * - ④ Fix 后 density 严格大于 0.55 判 fixed=true 入 Fixed。
 * - ⑤ 连续同参幂等，计 idempotent。
 * - ⑥ Thin / Thick / Fixed / Reset 四态穷尽。
 */
class Inksepia2Host(initial: SepiaSpec) {

    private companion object {
        /** 提取率下限（判据①）。 */
        const val EXTRACT_MIN = 0f

        /** 提取率上限（判据①）。 */
        const val EXTRACT_MAX = 1f

        /** 盐料下限（判据②）。 */
        const val SALT_MIN = 0f

        /** 盐料上限（判据②）。 */
        const val SALT_MAX = 1f

        /** 提取率项权重（判据③）。 */
        const val EXTRACT_WEIGHT = 0.8f

        /** 盐料项权重（判据③）。 */
        const val SALT_WEIGHT = 0.18f

        /** 浓度上限（判据③）。 */
        const val DENSITY_MAX = 1f

        /** 固定闸门：浓度严格大于 0.55 判已固定（判据④）。 */
        const val FIXED_GATE = 0.55f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: SepiaSpec = initial

    /** 当前墨汁提取率（已钳制）。 */
    private var extract: Float = seed.extractRatio

    /** 当前盐料配比（已钳制）。 */
    private var salt: Float = seed.saltRatio

    /** 当前墨色浓度（快照回读）。 */
    private var density: Float = derive(seed.extractRatio, seed.saltRatio)

    /** 当前是否已固定（快照回读）。 */
    private var fixed: Boolean = false

    /** 上一条原始提取率；判据⑤幂等比对。 */
    private var rawExtract: Float? = null

    /** 上一条原始盐料；判据⑤幂等比对。 */
    private var rawSalt: Float? = null

    /** 是否已完成过一次 Fix；判据⑤重复 Fix 幂等比对。 */
    private var fixedOnce: Boolean = false

    /** 宿主显式状态：Thin / Thick / Fixed / Reset。 */
    var stage: SepiaStage = SepiaStage.Thin
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SepiaMark = SepiaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inksepia2Stats = Inksepia2Stats.Empty
        private set

    /** 当前乌贼墨快照（不可变，外部只读）。 */
    val state: SepiaState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SepiaEvent): SepiaState {
        stats = stats.bump("eventTotal")
        return when (event) {
            is SepiaEvent.SetExtract -> onSetExtract(event.e)
            is SepiaEvent.SetSalt -> onSetSalt(event.s)
            SepiaEvent.Fix -> onFix()
            SepiaEvent.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): SepiaState = SepiaState(
        spec = SepiaSpec(extractRatio = extract, saltRatio = salt),
        density = density,
        fixed = fixed,
    )

    private fun onSetExtract(e: Float): SepiaState {
        if (!e.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同提取率幂等，早退不改状态，避免重复累计钳制计数。
        val idempotent = rawExtract != null && rawExtract == e
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = SepiaMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = e < EXTRACT_MIN || e > EXTRACT_MAX
        extract = e.coerceIn(EXTRACT_MIN, EXTRACT_MAX)
        rawExtract = e
        recompute()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = SepiaMark.CLAMPED
        } else {
            lastMark = SepiaMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onSetSalt(s: Float): SepiaState {
        if (!s.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同盐料幂等，早退不改状态。
        val idempotent = rawSalt != null && rawSalt == s
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = SepiaMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = s < SALT_MIN || s > SALT_MAX
        salt = s.coerceIn(SALT_MIN, SALT_MAX)
        rawSalt = s
        recompute()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = SepiaMark.CLAMPED
        } else {
            lastMark = SepiaMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onFix(): SepiaState {
        // 判据⑤：已固定过一次再 Fix 幂等，状态未改。
        if (fixedOnce) {
            stats = stats.bump("idempotentCount")
            lastMark = SepiaMark.IDEMPOTENT
            return snapshot()
        }
        fixedOnce = true
        if (density > FIXED_GATE) {
            fixed = true
            stage = SepiaStage.Fixed
            lastMark = SepiaMark.FIXED
            stats = stats.bump("fixedCount")
        } else {
            fixed = false
            stage = SepiaStage.Thick
            lastMark = SepiaMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onReset(): SepiaState {
        extract = seed.extractRatio
        salt = seed.saltRatio
        density = derive(extract, salt)
        fixed = false
        rawExtract = null
        rawSalt = null
        fixedOnce = false
        stage = SepiaStage.Reset
        lastMark = SepiaMark.PLAIN
        return snapshot()
    }

    /** 判据③：density = min(1, extract×0.8 + salt×0.18)；派生量只走本处。 */
    private fun recompute() {
        density = derive(extract, salt)
    }

    /** 调参后回读状态：Fixed 为粘性态，未固定回落 Thick；初始 Thin 只在首参前移出。 */
    private fun refreshStageAfterParam() {
        if (stage == SepiaStage.Fixed || stage == SepiaStage.Reset) {
            return
        }
        stage = SepiaStage.Thick
    }

    private fun invalid(): SepiaState {
        // 非有限输入进 INVALID 收口，不计 rejectedCount；拒数只记空态 / 非法下被挡回的动作。
        lastMark = SepiaMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    private fun derive(extract: Float, salt: Float): Float =
        min(DENSITY_MAX, extract * EXTRACT_WEIGHT + salt * SALT_WEIGHT)
}
