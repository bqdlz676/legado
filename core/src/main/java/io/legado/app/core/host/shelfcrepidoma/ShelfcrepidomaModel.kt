package io.legado.app.core.host.shelfcrepidoma

/**
 * 台基石阶（crepidoma）四态：Ready 找平正常；Degraded 有钳制或阶面过陡；
 * Empty 尚未设台阶；Failed 内部异常预留路径，纯 Int 输入路径不会发出。
 */
enum class CrepidomaStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 事件回执标记：OK 正常通过；CLAMPED 层数或总高被钳制；
 * STEEP 单阶高度超阈判过陡；IDEMPOTENT 重复提交同一规格；FAILED 输入兜底预留。
 */
enum class CrepidomaMark {

    OK,
    CLAMPED,
    STEEP,
    IDEMPOTENT,
    FAILED,
}

/**
 * 台基石阶规格：台阶层数与台基总高（毫米）。
 *
 * @param steps 台阶层数，有效区间 [1, 9]
 * @param totalHeightMm 台基总高，毫米，有效区间 [80, 1600]
 */
data class CrepidomaSpec(
    val steps: Int,
    val totalHeightMm: Int,
)

/**
 * 台基石阶只读状态：当前规格、登阶稳固度、是否过陡。
 *
 * @param spec 当前规格
 * @param steadiness 登阶稳固度，区间 [0, 1]，越大越稳
 * @param steep 单阶高度大于 220 毫米判定为过陡
 */
data class CrepidomaState(
    val spec: CrepidomaSpec,
    val steadiness: Float,
    val steep: Boolean,
)

/**
 * 台基石阶状态机输入事件封闭集合。
 *
 * 视觉层只把台基操作翻译成这些事件；钳制与过陡规则全部收口在
 * [ShelfcrepidomaHost]，外部不得就地改快照。
 */
sealed interface CrepidomaEvent {

    /** 设定台阶层数。 */
    data class SetSteps(
        val n: Int,
    ) : CrepidomaEvent

    /** 设定台基总高（毫米）。 */
    data class SetHeight(
        val mm: Int,
    ) : CrepidomaEvent

    /** 复位：回到未设台阶的初始态；累计统计不清零。 */
    data object Reset : CrepidomaEvent
}
