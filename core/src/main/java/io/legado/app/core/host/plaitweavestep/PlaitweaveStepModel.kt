package io.legado.app.core.host.plaitweavestep

/**
 * 编辫分阶模块的数据模型与阶次边界（草编工艺注记）。
 *
 * 适用条件：以单根草茎径（毫米）为判据，把下料过程切成五阶：
 * 选草 → 浸泡 → 起头 → 编辫 → 收边。四档边界把五阶隔开。
 */
object PlaitweaveStepConst {

    /** 边界一档：茎径达到此值升入浸泡阶（毫米）。 */
    const val BAND_1 = 1.0

    /** 边界二档：茎径达到此值升入起头阶（毫米）。 */
    const val BAND_2 = 1.8

    /** 边界三档：茎径达到此值升入编辫阶（毫米）。 */
    const val BAND_3 = 2.6

    /** 边界四档：茎径达到此值升入收边阶（毫米）。 */
    const val BAND_4 = 3.6

    /** 判定容差：与边界相差不足 1e-9 毫米视为恰在边界上，避免浮点抖动跳阶。 */
    const val EPSILON = 1e-9

    /** 茎径工艺上限（毫米）：超出不进入分阶。 */
    const val MAX_STEM_MM = 6.0

    /** 错误码：茎径非正。 */
    const val CODE_NON_POSITIVE = 201

    /** 错误码：茎径为 NaN。 */
    const val CODE_NAN = 202

    /** 错误码：茎径超上限。 */
    const val CODE_OVER = 203

    /** 成功码。 */
    const val CODE_OK = 0
}

/** 编辫五阶；code 即工序先后次序，便于按序排工。 */
enum class PlaitStep(val code: Int, val label: String) {
    SORT(0, "选草"),
    SOAK(1, "浸泡"),
    START(2, "起头"),
    BRAID(3, "编辫"),
    EDGE(4, "收边");

    companion object {
        /** 按次序取全部阶名，用于排出剩余工序路线。 */
        fun labels(): List<String> = entries.map { it.label }
    }
}

/** 分阶入参：草茎径（毫米）。 */
data class PlaitweaveStepInput(val diameterMm: Double)

/**
 * 分阶结果。
 *
 * @param lowerMm 本阶下界（毫米）；选草阶下界记 0。
 * @param upperMm 本阶上界（毫米）；收边阶上界记正无穷，展示时由上层处理。
 * @param hitBoundary 是否恰落在某条边界值上。
 * @param route 从当前阶到收边的剩余工序名序列。
 */
data class PlaitweaveStepResult(
    val code: Int,
    val message: String,
    val step: PlaitStep,
    val index: Int,
    val lowerMm: Double,
    val upperMm: Double,
    val hitBoundary: Boolean,
    val route: List<String>,
    val valid: Boolean
)

/** 阶次区间条目：一条边界档对应的上下界与工序名。 */
data class StepBand(
    val lowerMm: Double,
    val upperMm: Double,
    val step: PlaitStep,
    val label: String
)

/** 工序负荷：按各阶上手难度分轻、中、重，用于排工节奏。 */
enum class StepLoad(val label: String) {
    LIGHT("轻"),
    MEDIUM("中"),
    HEAVY("重");

    companion object {
        /**
         * 各阶负荷对照：选草轻、浸泡中、起头重、编辫重、收边中。
         * 为什么编辫与起头记重：这两阶要持续手上用力定形，工时消耗最高。
         */
        fun of(step: PlaitStep): StepLoad = when (step) {
            PlaitStep.SORT -> LIGHT
            PlaitStep.SOAK -> MEDIUM
            PlaitStep.START -> HEAVY
            PlaitStep.BRAID -> HEAVY
            PlaitStep.EDGE -> MEDIUM
        }
    }
}
