package io.legado.app.core.host.inkboneblack2

import kotlin.math.min

/**
 * 骨黑墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，炭料 / 胶料钳制、
 * 墨色深度折算与深墨达成判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、不做 IO / 日志 / 随机）。
 *
 * 迁移要点（对应派单判据）：
 * - ① charRatio 钳到 [0, 1]，越界计 clamped。
 * - ② glueRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ depth = min(1, 炭料×0.8 + 胶料×0.15)，钳到 [0, 1]。
 * - ④ charRatio > 0.6 时 cooled 须经 Cool 才置 true（判据④）。
 * - ⑤ 连续同参幂等，计 idempotent。
 * - ⑥ Raw / Burnt / Deep / Reset 四态穷尽。
 */
class Inkboneblack2Host(initial: BoneblackSpec) {

    private companion object {
        /** 炭料比下限（判据①）。 */
        const val CHAR_MIN = 0f

        /** 炭料比上限（判据①）。 */
        const val CHAR_MAX = 1f

        /** 胶料比下限（判据②）。 */
        const val GLUE_MIN = 0f

        /** 胶料比上限（判据②）。 */
        const val GLUE_MAX = 1f

        /** 炭料项权重（判据③）。 */
        const val CHAR_WEIGHT = 0.8f

        /** 胶料项权重（判据③）。 */
        const val GLUE_WEIGHT = 0.15f

        /** 墨色深度上限（判据③）。 */
        const val DEPTH_MAX = 1f

        /** 深墨闸门：depth 严格大于此值入 Deep（判据③④）。 */
        const val DEEP_GATE = 0.7f

        /** 退火闸门：炭料比严格大于此值，Cool 后 cooled 才置 true（判据④）。 */
        const val COOL_GATE = 0.6f
    }

    /** 构造初始规格，Reset 回此口径。 */
    private val seed: BoneblackSpec = clampSpec(initial)

    /** 当前炭料比（已钳制）。 */
    private var char: Float = seed.charRatio

    /** 当前胶料比（已钳制）。 */
    private var glue: Float = seed.glueRatio

    /** 当前墨色深度（快照回读）。 */
    private var depth: Float = computeDepth(seed.charRatio, seed.glueRatio)

    /** 是否已退火（快照回读）。 */
    private var cooled: Boolean = false

    /** 上一条原始炭料比；判据⑤幂等比对。 */
    private var rawChar: Float? = null

    /** 上一条原始胶料比；判据⑤幂等比对。 */
    private var rawGlue: Float? = null

    /** 宿主显式状态：Raw / Burnt / Deep / Reset。 */
    var stage: BoneblackStage = BoneblackStage.Raw
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BoneblackMark = BoneblackMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkboneblack2Stats = Inkboneblack2Stats.Empty
        private set

    /** 当前骨黑墨快照（不可变，外部只读）。 */
    val state: BoneblackState
        get() = snapshot()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkboneblack2Event): BoneblackState {
        stats = stats.bump("eventTotal")
        return when (event) {
            is Inkboneblack2Event.SetChar -> onSetChar(event.c)
            is Inkboneblack2Event.SetGlue -> onSetGlue(event.g)
            Inkboneblack2Event.Cool -> onCool()
            Inkboneblack2Event.Reset -> onReset()
        }
    }

    /** 当前快照显式出口：与 [dispatch] 回读同一不可变实例口径。 */
    fun snapshot(): BoneblackState = BoneblackState(
        spec = BoneblackSpec(charRatio = char, glueRatio = glue),
        depth = depth,
        cooled = cooled,
    )

    private fun onSetChar(c: Float): BoneblackState {
        if (!c.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同炭料比幂等，早退不改状态，避免重复累计钳制计数。
        val idempotent = rawChar != null && rawChar == c
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = BoneblackMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = c < CHAR_MIN || c > CHAR_MAX
        char = c.coerceIn(CHAR_MIN, CHAR_MAX)
        rawChar = c
        recomputeDepth()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = BoneblackMark.CLAMPED
        } else {
            lastMark = BoneblackMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onSetGlue(g: Float): BoneblackState {
        if (!g.isFinite()) {
            return invalid()
        }
        // 判据⑤：连续同胶料比幂等，早退不改状态。
        val idempotent = rawGlue != null && rawGlue == g
        if (idempotent) {
            stats = stats.bump("idempotentCount")
            lastMark = BoneblackMark.IDEMPOTENT
            return snapshot()
        }
        val clamped = g < GLUE_MIN || g > GLUE_MAX
        glue = g.coerceIn(GLUE_MIN, GLUE_MAX)
        rawGlue = g
        recomputeDepth()
        if (clamped) {
            stats = stats.bump("clampedCount")
            lastMark = BoneblackMark.CLAMPED
        } else {
            lastMark = BoneblackMark.PLAIN
        }
        stats = stats.bump("successCount")
        refreshStageAfterParam()
        return snapshot()
    }

    private fun onCool(): BoneblackState {
        // 判据④：炭料比 > 0.6 时 cooled 须经本事件才置 true；退火回读深度。
        cooled = char > COOL_GATE
        recomputeDepth()
        if (depth > DEEP_GATE) {
            stage = BoneblackStage.Deep
            lastMark = BoneblackMark.DEEP
            stats = stats.bump("deepCount")
        } else {
            stage = BoneblackStage.Burnt
            lastMark = BoneblackMark.PLAIN
        }
        stats = stats.bump("successCount")
        return snapshot()
    }

    private fun onReset(): BoneblackState {
        char = seed.charRatio
        glue = seed.glueRatio
        depth = computeDepth(char, glue)
        cooled = false
        rawChar = null
        rawGlue = null
        stage = BoneblackStage.Reset
        lastMark = BoneblackMark.PLAIN
        return snapshot()
    }

    /** 判据③：depth = min(1, 炭料×0.8 + 胶料×0.15)。 */
    private fun recomputeDepth() {
        depth = computeDepth(char, glue)
    }

    /** 调参后回读状态：Deep 为粘性态，未达深墨回落 Burnt。 */
    private fun refreshStageAfterParam() {
        if (stage == BoneblackStage.Deep) {
            return
        }
        stage = BoneblackStage.Burnt
    }

    private fun invalid(): BoneblackState {
        // 非有限输入进 INVALID 收口，不改快照、不计 rejectedCount；拒数只记空态 / 非法下被挡回的动作。
        lastMark = BoneblackMark.INVALID
        stats = stats.bump("invalidCount")
        return snapshot()
    }

    private fun clampSpec(spec: BoneblackSpec): BoneblackSpec = BoneblackSpec(
        charRatio = spec.charRatio.coerceIn(CHAR_MIN, CHAR_MAX),
        glueRatio = spec.glueRatio.coerceIn(GLUE_MIN, GLUE_MAX),
    )

    private fun computeDepth(c: Float, g: Float): Float =
        min(DEPTH_MAX, c * CHAR_WEIGHT + g * GLUE_WEIGHT)
}
