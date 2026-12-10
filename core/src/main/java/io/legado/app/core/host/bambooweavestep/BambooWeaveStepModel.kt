package io.legado.app.core.host.bambooweavestep

/**
 * 编帮分阶注记：五道工序与帮高边界表。
 * 口径：簸箕编作流程，按帮高落阶；纯数据模型，不接平台依赖。
 */
enum class WeaveStage(
    val index: Int,
    val label: String
) {
    // 破篾：备料阶段，帮高尚未起。
    SPLIT_STRIP(1, "破篾"),

    // 编底：铺底篾成箕底。
    WEAVE_BASE(2, "编底"),

    // 起帮：沿底缘立篾起帮壁。
    RAISE_SIDE(3, "起帮"),

    // 收口：帮壁编到高位，收边加固。
    CLOSE_RIM(4, "收口"),

    // 上提手：帮体定型后加装提手。
    ADD_HANDLE(5, "上提手"),

    // 未定阶：入参非法时的兜底归属，不对应真实工序。
    UNKNOWN(0, "未定阶")
}

object StepBoundary {
    // 四道帮高边界（cm），把五道工序隔开；取值对应手工簸箕常见帮高档位。
    const val B1 = 4.0
    const val B2 = 9.0
    const val B3 = 15.0
    const val B4 = 22.0

    // 合法帮高区间：低于 HEIGHT_MIN 视为未起帮的非法尺寸，高于 HEIGHT_MAX 超出可编范围。
    const val HEIGHT_MIN = 0.0
    const val HEIGHT_MAX = 30.0

    // 边界贴合容差（cm）：高度落在任一边界 ±0.2cm 内视为临界，提示即将转阶。
    const val EPS = 0.2
}

/** 工序工艺注记：参考工时（分钟）与本阶用料要点，随枚举一起维护，不落外部配置。 */
enum class StepHint(
    val stage: WeaveStage,
    val laborMin: Int,
    val materialNote: String
) {
    HINT_SPLIT(WeaveStage.SPLIT_STRIP, 20, "破篾：篾条剔宽 0.8cm，去青皮留篾黄"),
    HINT_BASE(WeaveStage.WEAVE_BASE, 25, "编底：横直篾交错压一挑一，底心不留松眼"),
    HINT_RAISE(WeaveStage.RAISE_SIDE, 30, "起帮：沿底缘立篾，间距均匀不歪斜"),
    HINT_RIM(WeaveStage.CLOSE_RIM, 15, "收口：帮顶编锁边篾，防篾头散开"),
    HINT_HANDLE(WeaveStage.ADD_HANDLE, 10, "上提手：双耳固定在帮口两侧，对称受力"),
    HINT_UNKNOWN(WeaveStage.UNKNOWN, 0, "未定阶：无工艺注记")
}

// 错误码：0 合格；201 非有限值；202 帮高越界。
const val STEP_OK = 0
const val STEP_ERR_NONFINITE = 201
const val STEP_ERR_RANGE = 202

/** 分阶输入：只取帮高（cm），落阶由边界表判定。 */
data class BambooWeaveStepInput(
    val sideHeight: Double
)

/** 分阶结果：工序枚举、阶号、档位说明、错误码与备注。 */
data class BambooWeaveStepResult(
    val stage: WeaveStage,
    val stageIndex: Int,
    val bandLabel: String,
    val code: Int,
    val note: String
)

/**
 * 分阶明细：距上下边界的余量与档宽，供排产判断是否临近转阶。
 * 非法入参各项置 0，不抛异常。
 */
data class StepDetail(
    val height: Double,
    val lowerBoundary: Double,
    val upperBoundary: Double,
    val bandWidth: Double,
    val distanceToNext: Double,
    val atBoundary: Boolean
)

/** 工序流转记录：相邻两道工序是否顺次；回跳单独标记，便于复盘返工节点。 */
data class StepTransition(
    val from: WeaveStage,
    val to: WeaveStage,
    val forward: Boolean,
    val backward: Boolean
)
