package io.legado.app.core.host.inkbrazilwood

/**
 * 巴西木红（brazilwood）模型（包 B）。
 *
 * 解决什么：按木屑浸出浓度与媒染次数，推算绯红艳丽度与是否发褐；纯 JVM 纯数据，
 * 不碰文件系统、网络与系统时钟，可离线单测。
 *
 * 口径（对齐派单判据）：
 * - extractRatio 钳到 [EXTRACT_MIN, EXTRACT_MAX]，越界计 clamped（判据①）；
 * - mordantRounds 钳到 [MORDANT_MIN, MORDANT_MAX]，越界计 clamped（判据②）；
 * - scarlet = min(1f, extractRatio * 0.7f + mordantRounds / 8f * 0.3f)，再钳到 [0,1]（判据③）；
 * - mordantRounds > [BROWN_ROUND] 时 browned=true，计 browned（判据④）；
 * - 同 extract+mordant 重复设定计 idempotent（判据⑤）；
 * - 四态 Empty / Ready / Degraded(有 clamped 或 browned) / Failed（判据⑥）。
 */

/** 浸出浓度下限。 */
const val EXTRACT_MIN: Float = 0f

/** 浸出浓度上限。 */
const val EXTRACT_MAX: Float = 1f

/** 媒染次数下限。 */
const val MORDANT_MIN: Int = 0

/** 媒染次数上限。 */
const val MORDANT_MAX: Int = 8

/** 发褐阈值：媒染次数大于该值即判发褐。 */
const val BROWN_ROUND: Int = 6

/** 艳丽度浸出浓度权重。 */
const val EXTRACT_WEIGHT: Float = 0.7f

/** 艳丽度媒染次数权重。 */
const val MORDANT_WEIGHT: Float = 0.3f

/** 染色阶段：未设浸出 / 就绪 / 降级 / 失败。 */
enum class BrazilwoodStage {
    Empty,
    Ready,
    Degraded,
    Failed,
}

/**
 * 染剂规格（钳制后的取值，外部只读）。
 *
 * @property extractRatio 木屑浸出浓度，取值 [0,1]。
 * @property mordantRounds 媒染次数。
 */
data class BrazilwoodSpec(
    val extractRatio: Float,
    val mordantRounds: Int,
)

/**
 * 染色状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格（钳制后）。
 * @property scarlet 绯红艳丽度，取值 [0,1]。
 * @property browned 是否发褐。
 * @property stage 当前阶段。
 */
data class BrazilwoodState(
    val spec: BrazilwoodSpec,
    val scarlet: Float,
    val browned: Boolean,
    val stage: BrazilwoodStage,
) {

    companion object {
        /** 空快照：浓度 0、媒染 0、艳丽度 0、未发褐、Empty 态。 */
        val Empty: BrazilwoodState = BrazilwoodState(
            spec = BrazilwoodSpec(extractRatio = EXTRACT_MIN, mordantRounds = MORDANT_MIN),
            scarlet = 0f,
            browned = false,
            stage = BrazilwoodStage.Empty,
        )
    }
}

/** 染色事件封闭集合：迁移规则收口在 [BrazilwoodHost]。 */
sealed interface BrazilwoodEvent {

    /** 设定木屑浸出浓度；越界由 Host 钳制。 */
    data class SetExtract(val ratio: Float) : BrazilwoodEvent

    /** 设定媒染次数；越界由 Host 钳制。 */
    data class SetMordant(val rounds: Int) : BrazilwoodEvent

    /** 回到初始空状态；累计统计不清零。 */
    data object Reset : BrazilwoodEvent
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class BrazilwoodMark {
    PLAIN,
    SET_EXTRACT,
    SET_MORDANT,
    CLAMPED,
    BROWNED,
    IDEMPOTENT,
    REJECTED,
    FAILED,
}
