package io.legado.app.core.host.rodplacestep

/**
 * 布算分阶包：把一次摆筹过程切为正置 / 斜置 / 满五 / 进位 / 清盘五阶，
 * 给出四档绌筹、纵筹切换位边界与落阶判定；边界归属在主机写死并注明理由。
 */

/** 五阶枚举：code 与推进顺序一致，便于批次汇总按阶号归类。 */
enum class Stage(val code: Int, val label: String) {
    ZHENG_ZHI(0, "正置"),
    XIE_ZHI(1, "斜置"),
    MAN_WU(2, "满五"),
    JIN_WEI(3, "进位"),
    QING_PAN(4, "清盘");

    companion object {
        /** 按阶号反查；越界号返回正置，保证调用方拿到确定枚举。 */
        fun byCode(code: Int): Stage = entries.firstOrNull { it.code == code } ?: ZHENG_ZHI
    }
}

/** 筹式取向：纵筹竖直摆，绌筹（横式）斜侧摆；按数位奇偶循环切换。 */
enum class Orientation(val label: String) {
    ZONG("纵筹"),
    CHU("绌筹");

    companion object {
        /** 按数位反查取向；非正数位回纵筹，保证确定返回。 */
        fun forPlace(place: Int): Orientation = if (place % 2 == 1) ZONG else CHU
    }
}

/** 分阶常量：进度 ∈ [0,1]；四个阈值把全程切成五段。 */
object StepLimits {
    const val MIN_PROGRESS = 0.0
    const val MAX_PROGRESS = 1.0

    /** 四档切换位边界：斜置 / 满五 / 进位 / 清盘的起始进度。 */
    val BOUNDARIES: List<Double> = listOf(0.20, 0.40, 0.65, 0.90)

    /** 数位取向切换位：个位→十位、十位→百位、百位→千位、千位→万位。 */
    val PLACE_SWITCHES: List<Int> = listOf(1, 2, 3, 4)

    const val MIN_PLACE = 1
    const val MAX_PLACE = 36
}

/** 入参：布算完成度、盘上现存筹数、当前所在数位（从 1 起）。 */
data class StepInput(
    val progress: Double,
    val rodsOnBoard: Int,
    val place: Int
)

/**
 * 出参：落阶、取向、命中边界与跨档记录全部给确定值；
 * 非法入参走 code 分流，不返回 null、不抛异常。
 */
data class StepResult(
    val ok: Boolean,
    val code: Int,
    val stage: Stage,
    val stageIndex: Int,
    val orientation: Orientation,
    val boundaryMatched: Double?,
    val crossedBoundaries: List<Double>,
    val message: String
)

/** 错误码表：0 成功；1 进度非法；2 盘筹数非法；3 数位非法；4 非有限值。 */
object StepCode {
    const val OK = 0
    const val BAD_PROGRESS = 1
    const val BAD_RODS = 2
    const val BAD_PLACE = 3
    const val NON_FINITE = 4
}
