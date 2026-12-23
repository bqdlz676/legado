package io.legado.app.core.host.inkdutchpink

/**
 * 荷兰粉（dutch pink）四态：Ready 暖粉糯感正常；Degraded 有钳制或泛碱；
 * Empty 尚未设茜素底；Failed 内部异常预留路径，纯 JVM 输入路径不会发出。
 */
enum class DutchpinkStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 事件回执标记：OK 正常通过；CLAMPED 茜素底或白垩量被钳制；
 * CHALKY 白垩过量判定泛碱；IDEMPOTENT 重复提交同一配比；FAILED 输入非有限值兜底。
 */
enum class DutchpinkMark {

    OK,
    CLAMPED,
    CHALKY,
    IDEMPOTENT,
    FAILED,
}

/**
 * 荷兰粉配比：茜素底与白垩调量。
 *
 * @param madderBase 茜素底占比，有效区间 [0, 1]
 * @param chalkLoad 白垩调量，有效区间 [0, 1]
 */
data class DutchpinkSpec(
    val madderBase: Float,
    val chalkLoad: Float,
)

/**
 * 荷兰粉只读状态：当前配比、暖粉糯感、是否泛碱。
 *
 * @param spec 当前配比
 * @param warmth 暖粉糯感，区间 [0, 1]，越大越暖糯
 * @param chalky 白垩量大于 0.8 判定泛碱
 */
data class DutchpinkState(
    val spec: DutchpinkSpec,
    val warmth: Float,
    val chalky: Boolean,
)

/**
 * 荷兰粉状态机输入事件封闭集合。
 *
 * 视觉层只把配色操作翻译成这些事件；钳制与泛碱规则全部收口在
 * [InkdutchpinkHost]，外部不得就地改快照。
 */
sealed interface DutchpinkEvent {

    /** 设定茜素底占比。 */
    data class SetBase(
        val v: Float,
    ) : DutchpinkEvent

    /** 设定白垩调量。 */
    data class SetChalk(
        val v: Float,
    ) : DutchpinkEvent

    /** 复位：回到未设茜素底的初始态；累计统计不清零。 */
    data object Reset : DutchpinkEvent
}
