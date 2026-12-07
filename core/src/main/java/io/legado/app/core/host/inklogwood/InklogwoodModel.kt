package io.legado.app.core.host.inklogwood

/**
 * 苏木黑（logwood）四态：Ready 染黑正常；Degraded 有钳制或偏灰；
 * Empty 尚未设浸出次数；Failed 非有限浮点输入兜底路径。
 */
enum class LogwoodStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 事件回执标记：OK 正常通过；CLAMPED 浸出次数或铁媒量被钳制；
 * GREYING 铁媒过量判定偏灰；IDEMPOTENT 重复提交同一规格；FAILED 输入非有限值兜底。
 */
enum class LogwoodMark {

    OK,
    CLAMPED,
    GREYING,
    IDEMPOTENT,
    FAILED,
}

/**
 * 苏木染黑规格：浸出次数与铁媒量。
 *
 * @param steeps 浸出次数，有效区间 [0, 12]
 * @param ironMordant 铁媒配比，有效区间 [0, 1]
 */
data class LogwoodSpec(
    val steeps: Int,
    val ironMordant: Float,
)

/**
 * 苏木染黑只读状态：当前规格、紫黑浓重度、是否偏灰。
 *
 * @param spec 当前规格
 * @param depth 浓重度，区间 [0, 1]，越大越紫黑
 * @param greying 铁媒量大于 0.7 判定为偏灰
 */
data class LogwoodState(
    val spec: LogwoodSpec,
    val depth: Float,
    val greying: Boolean,
)

/**
 * 苏木染黑状态机输入事件封闭集合。
 *
 * 视觉层只把染色操作翻译成这些事件；钳制与偏灰规则全部收口在
 * [InklogwoodHost]，外部不得就地改快照。
 */
sealed interface LogwoodEvent {

    /** 设定浸出次数。 */
    data class SetSteeps(
        val n: Int,
    ) : LogwoodEvent

    /** 设定铁媒配比。 */
    data class SetIron(
        val v: Float,
    ) : LogwoodEvent

    /** 复位：回到未设浸出次数的初始态；累计统计不清零。 */
    data object Reset : LogwoodEvent
}
