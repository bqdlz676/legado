package io.legado.app.core.host.blendcinnabarstep

/**
 * 捣硃分阶注记——模型层。
 * 职责：钉死五阶工序名称、四档稠度边界与错误码形状。
 * 适用条件：稠度按 0–100 的相对评分计，分数越高越接近成品膏体；不替代实际裱样验稠。
 */

/** 稠度评分合法下限：0 为干粉刚研开的最散状态。 */
const val MIN_CONSISTENCY = 0.0
/** 稠度评分合法上限：100 为封盖前的成膏状态。 */
const val MAX_CONSISTENCY = 100.0

/** 边界一档：达到 20 分即由研硃跨入配油。 */
const val BOUNDARY_1 = 20.0
/** 边界二档：达到 40 分即由配油跨入捣揉。 */
const val BOUNDARY_2 = 40.0
/** 边界三档：达到 60 分即由捣揉跨入入盒。 */
const val BOUNDARY_3 = 60.0
/** 边界四档：达到 80 分即由入盒跨入封盖。 */
const val BOUNDARY_4 = 80.0

/** 工序一阶：研硃，干磨朱砂细粉。 */
const val STAGE_GRIND = 1
/** 工序二阶：配油，调入护发油搅匀。 */
const val STAGE_OIL = 2
/** 工序三阶：捣揉，杵捣揉压使硃油抱合。 */
const val STAGE_POUND = 3
/** 工序四阶：入盒，膏体盛入印泥盒。 */
const val STAGE_FILL = 4
/** 工序五阶：封盖，成型后压平封盒。 */
const val STAGE_SEAL = 5

/** 分阶错误码：用码留档，不抛异常。 */
object StepCode {
    /** 稠度在合法区间，落阶有效。 */
    const val OK = 0
    /** 稠度为 NaN 或无穷大。 */
    const val ERR_NAN = 1
    /** 稠度低于下限 0。 */
    const val ERR_LOW = 2
    /** 稠度高于上限 100。 */
    const val ERR_HIGH = 3
}

/**
 * 单次落阶结果。
 *
 * @property consistency 输入稠度评分
 * @property stageIndex 落阶序号 1–5，非法入参记 0
 * @property stageName 落阶工序名
 * @property lowerBound 本阶稠度闭下界（含）
 * @property upperBound 本阶稠度开下界之上的开上界（不含），末阶记上限
 * @property code 判定错误码，见 [StepCode]
 * @property note 人话判语，说明落阶或越界原因
 */
data class BlendCinnabarStepModel(
    val consistency: Double,
    val stageIndex: Int,
    val stageName: String,
    val lowerBound: Double,
    val upperBound: Double,
    val code: Int,
    val note: String,
)

/** 四档边界按低到高排列，供批量复核区间划分，顺序与判定分支一致。 */
val STEP_BOUNDARIES: List<Double> = listOf(BOUNDARY_1, BOUNDARY_2, BOUNDARY_3, BOUNDARY_4)

/**
 * 五阶工艺简述。
 * 为什么单独成表：阶号与工序名在判定分支、统计摘要、台账文案三处复用，
 * 集中一处改名不改逻辑，避免三处文案各写一套。
 */
val STAGE_DESCRIPTIONS: Map<Int, String> = mapOf(
    STAGE_GRIND to "干磨朱砂至细粉，除去粗粒",
    STAGE_OIL to "调入护发油，使粉料初步润湿",
    STAGE_POUND to "杵捣揉压，硃料与油抱合成团",
    STAGE_FILL to "膏体盛入印泥盒，摊平待熟",
    STAGE_SEAL to "表面压平，封盒静置成型",
)

/**
 * 单阶区间说明。
 *
 * @property index 阶号 1–5
 * @property name 工序名
 * @property lower 稠度闭下界（含）
 * @property upper 稠度开上界（不含），末阶记上限
 */
data class StageInterval(
    val index: Int,
    val name: String,
    val lower: Double,
    val upper: Double,
)

/** 五阶区间按序排列，与判定分支、边界归属规则一一对应。 */
val STAGE_INTERVALS: List<StageInterval> = listOf(
    StageInterval(STAGE_GRIND, "研硃", MIN_CONSISTENCY, BOUNDARY_1),
    StageInterval(STAGE_OIL, "配油", BOUNDARY_1, BOUNDARY_2),
    StageInterval(STAGE_POUND, "捣揉", BOUNDARY_2, BOUNDARY_3),
    StageInterval(STAGE_FILL, "入盒", BOUNDARY_3, BOUNDARY_4),
    StageInterval(STAGE_SEAL, "封盖", BOUNDARY_4, MAX_CONSISTENCY),
)
