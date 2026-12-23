package io.legado.app.core.host.readingthermae

/**
 * 浴场读室（thermae）四态：Ready 水温适读；Degraded 有钳制或闷浊；
 * Empty 尚未设水温；Failed 内部异常预留路径，纯 Int 输入路径不会发出。
 */
enum class ThermaeStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 事件回执标记：OK 正常通过；CLAMPED 水温或池数被钳制；
 * STUFFY 水温超阈判闷浊；IDEMPOTENT 重复提交同一规格；FAILED 输入兜底预留。
 */
enum class ThermaeMark {

    OK,
    CLAMPED,
    STUFFY,
    IDEMPOTENT,
    FAILED,
}

/**
 * 浴场读室规格：水温（摄氏度）与池数。
 *
 * @param waterTempC 水温，摄氏度，有效区间 [10, 60]
 * @param pools 池数，有效区间 [1, 5]
 */
data class ThermaeSpec(
    val waterTempC: Int,
    val pools: Int,
)

/**
 * 浴场读室只读状态：当前规格、适读时长、是否闷浊。
 *
 * @param spec 当前规格
 * @param comfort 适读舒适度，区间 [0, 1]，越大越宜久读
 * @param stuffy 水温大于 45 摄氏度判定为闷浊
 */
data class ThermaeState(
    val spec: ThermaeSpec,
    val comfort: Float,
    val stuffy: Boolean,
)

/**
 * 浴场读室状态机输入事件封闭集合。
 *
 * 视觉层只把浴场操作翻译成这些事件；钳制与闷浊规则全部收口在
 * [ReadingthermaeHost]，外部不得就地改快照。
 */
sealed interface ThermaeEvent {

    /** 设定水温（摄氏度）。 */
    data class SetTemp(
        val c: Int,
    ) : ThermaeEvent

    /** 设定池数。 */
    data class SetPools(
        val n: Int,
    ) : ThermaeEvent

    /** 复位：回到未设水温的初始态；累计统计不清零。 */
    data object Reset : ThermaeEvent
}
