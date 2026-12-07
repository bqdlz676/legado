package io.legado.app.core.host.gearwheelstep

/**
 * 传动分阶模型：把水磨传动链切成五阶，给出四档传动比边界与落阶判定。
 * 口径只做工艺注记：输入传动比（或主/从动齿数）→ 落哪一阶；非法输入返回错误码，不抛异常。
 */

/** 传动比常规模型区间：下限大于 0，上限 100；超出视为齿系不匹配，判废不外推。 */
internal object StepBound {
    const val RATIO_MIN = 0.0
    const val RATIO_MAX = 100.0

    /** 四档边界：引水→冲轮 1.0；冲轮→啮合 3.0；啮合→上扇 6.0；上扇→下扇 10.0。 */
    const val B1 = 1.0
    const val B2 = 3.0
    const val B3 = 6.0
    const val B4 = 10.0
}

/** 五阶传动链：序号从 0 起，便于统计表按位累加。 */
enum class Stage(val index: Int, val label: String) {
    Diversion(0, "引水"),
    Impulse(1, "冲轮"),
    Mesh(2, "齿轮啮合"),
    UpperStone(3, "上扇转动"),
    LowerStone(4, "下扇承压")
}

/** 单档边界：序号、两侧阶名、阈值；边界归属口径见宿主落阶判定注释。 */
data class Boundary(val order: Int, val fromStage: String, val toStage: String, val value: Double)

/** 四档边界对照表：顺序即传动链自上游向下游，供注记展示与复核。 */
internal object StepBoundaryTable {
    val entries: List<Boundary> = listOf(
        Boundary(1, "引水", "冲轮", StepBound.B1),
        Boundary(2, "冲轮", "齿轮啮合", StepBound.B2),
        Boundary(3, "齿轮啮合", "上扇转动", StepBound.B3),
        Boundary(4, "上扇转动", "下扇承压", StepBound.B4)
    )
}

/** 错误码：用枚举而非异常；新增档位只加一项，不改调用方签名。 */
enum class StepCode {
    Ok,
    RatioInvalid,
    NaNDetected,
    TeethInvalid,
    OutOfRange
}

/** 传动输入：传动比可直接给，也可由主/从动齿数折算；齿数为正整数。 */
data class StepSpec(
    val ratio: Double,
    val drivingTeeth: Int,
    val drivenTeeth: Int
)

/** 落阶结果：所在阶、传动比、齿数折算比、越过的边界序号；字段只读，可复算。 */
data class StepAssigned(
    val stage: Stage,
    val ratio: Double,
    val teethRatio: Double,
    val crossedBoundary: Int
)

/** 结果密封类：落阶携带数值，判废携带错误码与理由；全链路不返回 null。 */
sealed class StepResult {
    data class Assigned(val assigned: StepAssigned) : StepResult()
    data class Rejected(val code: StepCode, val reason: String) : StepResult()
}

/** 宿主对外状态：Ready 已落阶；Degraded 贴边但可判；Empty 尚无输入；Failed 判废。 */
sealed class StepState {
    object Idle : StepState()
    data class Ready(val assigned: StepAssigned) : StepState()
    data class Degraded(val assigned: StepAssigned) : StepState()
    data class Empty(val note: String) : StepState()
    data class Failed(val code: StepCode, val reason: String) : StepState()
}

/** 宿主动作：Assign 触发落阶；Inspect 回看；Reset 回空态。 */
sealed class StepAction {
    data class Assign(val spec: StepSpec) : StepAction()
    object Inspect : StepAction()
    object Reset : StepAction()
}
