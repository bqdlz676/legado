package io.legado.app.core.host.shelfstylobate

/**
 * 柱座台（stylobate）四态：Ready 找平正常；Degraded 有钳制或沉降；
 * Empty 尚未设台面；Failed 内部异常预留路径，纯 JVM 输入路径不会发出。
 */
enum class StylobateStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 事件回执标记：OK 正常通过；CLAMPED 进深或阶数被钳制；
 * SUBSIDED 阶数不足判定沉降；IDEMPOTENT 重复提交同一规格；FAILED 输入非有限值兜底。
 */
enum class StylobateMark {

    OK,
    CLAMPED,
    SUBSIDED,
    IDEMPOTENT,
    FAILED,
}

/**
 * 柱座台规格：台面进深与阶数。
 *
 * @param deckDepthMm 台面进深，毫米，有效区间 [50, 1200]
 * @param stepCount 阶数，有效区间 [1, 5]
 */
data class StylobateSpec(
    val deckDepthMm: Float,
    val stepCount: Int,
)

/**
 * 柱座台只读状态：当前规格、找平度、是否沉降。
 *
 * @param spec 当前规格
 * @param levelness 找平度，区间 [0, 1]，越大越平
 * @param subsided 阶数不足（小于 2）判定为沉降
 */
data class StylobateState(
    val spec: StylobateSpec,
    val levelness: Float,
    val subsided: Boolean,
)

/**
 * 柱座台状态机输入事件封闭集合。
 *
 * 视觉层只把台座操作翻译成这些事件；钳制与沉降规则全部收口在
 * [ShelfstylobateHost]，外部不得就地改快照。
 */
sealed interface StylobateEvent {

    /** 设定台面进深（毫米）。 */
    data class SetDepth(
        val v: Float,
    ) : StylobateEvent

    /** 设定阶数。 */
    data class SetSteps(
        val n: Int,
    ) : StylobateEvent

    /** 复位：回到未设台面的初始态；累计统计不清零。 */
    data object Reset : StylobateEvent
}
