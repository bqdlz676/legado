package io.legado.app.core.host.bracingpoststep

/**
 * 髹弦分阶注记：按漆灰累计厚度把琴作工序切五阶——择材 / 掏槽 / 合琴 / 髹漆 / 上弦。
 * 为什么按厚度分阶：漆灰层数与厚度随工序递增，厚度是可实测的工序刻度，比凭印象判阶段更可回溯。
 * 适用条件：纯 JVM 工艺注记，不读系统钟；nowMs 由外层注入，供注记条目落册时刻对照。
 */

/**
 * 五阶枚举：下界不含、上界含（闭区间归低阶）。
 * 边界归属写死：厚度恰等于某阶上界时归入该低一阶。理由：注记按「厚度已抵该档上限」入册，
 * 边界值归低一阶可避免同一工件在两档重复计数；上弦阶上界为正无穷，永不抵界。
 */
enum class BracingStep(
    val code: String,
    val label: String,
    val lowerBound: Double,
    val upperBound: Double,
    val order: Int,
    val manHours: Double
) {
    SELECT_MATERIAL("select_material", "择材", 0.0, 0.2, 0, 4.0),
    HOLLOW("hollow", "掏槽", 0.2, 0.6, 1, 8.0),
    JOIN("join", "合琴", 0.6, 1.2, 2, 12.0),
    LACQUER("lacquer", "髹漆", 1.2, 2.0, 3, 24.0),
    STRING("string", "上弦", 2.0, Double.POSITIVE_INFINITY, 4, 3.0);

    /** 是否抵本阶上界：上弦阶上界为无穷，永不抵界，供注记标注「抵界」。 */
    fun isAtUpperBound(thickness: Double): Boolean = thickness == upperBound

    /** 本阶是否早于另一阶：按阶序比较，阶序小者工序在前。 */
    fun earlierThan(other: BracingStep): Boolean = order < other.order
}

/**
 * 落阶结果：阶别、原厚度、是否抵界、错误码与说明。
 * 非法入参也返回确定对象：阶别给择材作中性兜底，错误码非 0 表示不可用，不抛异常。
 */
data class BracingpostStepResult(
    val step: BracingStep,
    val thicknessMm: Double,
    val isBoundary: Boolean,
    val errorCode: Int,
    val message: String
) {

    /** 是否有效落阶：错误码为 0 才算通过。 */
    val isOk: Boolean
        get() = errorCode == 0

    companion object {
        /** 错误码：厚度非有限值（NaN / 正负无穷），无法落阶。 */
        const val CODE_NONFINITE: Int = 2001

        /** 错误码：厚度为负，漆灰不可为负厚。 */
        const val CODE_NEGATIVE: Int = 2002

        /** 空结果：全零空表，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BracingpostStepResult = BracingpostStepResult(
            BracingStep.SELECT_MATERIAL, 0.0, false, 0, "空规格"
        )
    }
}

/**
 * 分阶四态：Ready 落阶通过；Degraded 抵界需复核；Empty 无条目；Failed 非法入参。
 * 为什么保留 Degraded：抵界工件未必跨档，降级态把「在档内但贴界」与「彻底不能入册」分开。
 */
sealed class BracingpostStepState {

    /** 厚度在档内且未抵界，落阶结果齐备。 */
    data class Ready(val result: BracingpostStepResult) : BracingpostStepState()

    /** 厚度恰抵阶界，结果保留，附注复核理由。 */
    data class Degraded(val result: BracingpostStepResult, val reason: String) : BracingpostStepState()

    /** 条目序列为空，没有可落阶对象。 */
    data class Empty(val reason: String) : BracingpostStepState()

    /** 非法入参：错误码与 result.errorCode 同位口径，分支可读码定位问题。 */
    data class Failed(val errorCode: Int, val reason: String) : BracingpostStepState()
}

/**
 * 两阶对照口径：工序先后次序、厚度差与对照结论。
 */
data class BracingpostStepComparison(
    val leftStep: BracingStep,
    val rightStep: BracingStep,
    val thicknessGap: Double,
    val earlierId: String,
    val note: String
)
