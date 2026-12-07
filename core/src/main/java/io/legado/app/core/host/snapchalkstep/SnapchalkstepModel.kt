package io.legado.app.core.host.snapchalkstep

/**
 * 弹线五道工序阶：取线、蘸墨、定桩、弹线、校直。
 * 序号即工序先后，也对应线径由细到粗的落阶位置；
 * 为什么用枚举而不是裸数字：落阶判定要在注记里带出工序名，枚举可同时挂中文标签。
 */
enum class SnapchalkstepStage(val index: Int, val label: String) {
    DRAW_LINE(0, "取线"),
    DIP_INK(1, "蘸墨"),
    SET_STAKE(2, "定桩"),
    SNAP_LINE(3, "弹线"),
    STRAIGHTEN(4, "校直");

    companion object {
        /** 按下标取回工序；越界返回 null，由调用方兜底，不在枚举内抛异常。 */
        fun byIndex(index: Int): SnapchalkstepStage? = values().firstOrNull { it.index == index }
    }
}

/**
 * 线径落阶结果：记录原始线径、落阶工序、档位注记、是否压在边界上、错误码。
 * 边界命中标志用于复核归属口径：恰在边界上的线径应按写死的低阶归属落档。
 */
data class SnapchalkstepResult(
    val diameter: Double,
    val stage: SnapchalkstepStage,
    val stageIndex: Int,
    val bandLabel: String,
    val boundaryHit: Boolean,
    val errorCode: Int,
    val note: String
) {
    val ok: Boolean
        get() = errorCode == SnapchalkstepCode.OK
}

/**
 * 工序顺序复核结果：传入一串工序下标，判断是否按取线到校直单向递进。
 * gaps 记录相邻两道之间跳过的阶数；ordered 为 true 表示无回跳、无重复倒序。
 */
data class SnapchalkstepSequenceResult(
    val indices: List<Int>,
    val ordered: Boolean,
    val gaps: List<Int>,
    val errorCode: Int,
    val note: String
)

/**
 * 档位边界注记：工序阶对应的线径下界与上界（mm）。
 * 闭左开右口径由 Host 判定，这里只存边界值供注记排版与复核对照。
 */
data class SnapchalkstepBand(
    val stage: SnapchalkstepStage,
    val lowerBound: Double,
    val upperBound: Double,
    val inclusiveLower: Boolean,
    val inclusiveUpper: Boolean
)

/** 错误码：0 正常；1 线径非正；2 含 NaN/无穷；3 超上限；4 低于下限；5 工序下标越界。 */
object SnapchalkstepCode {
    const val OK = 0
    const val NON_POSITIVE = 1
    const val NON_FINITE = 2
    const val OVER_LIMIT = 3
    const val UNDER_LIMIT = 4
    const val BAD_STAGE_INDEX = 5
}

/**
 * 分阶常量：四道线径边界（mm）与上下限。
 * 边界归属写死为归低一阶：直径恰等于边界时，并入下标更小的前一道工序。
 */
object SnapchalkstepConst {
    const val BOUNDARY_1 = 0.8
    const val BOUNDARY_2 = 1.2
    const val BOUNDARY_3 = 1.8
    const val BOUNDARY_4 = 2.5
    const val MAX_DIAMETER = 30.0
    const val MIN_DIAMETER = 0.05
}
