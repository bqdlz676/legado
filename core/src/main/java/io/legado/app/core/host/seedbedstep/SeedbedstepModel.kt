package io.legado.app.core.host.seedbedstep

// 采制阶段判定：按含水率把一批药材落到育苗/移栽/采收/曝晒/封藏五阶之一。
// 本包只做种植与采制进程的阶段归类，不作任何医学建议；非法含水率返回错误态，不抛异常。

/** 采制五阶：code 按进程顺序递增，label 为阶段中文名。 */
enum class BedStage(val code: Int, val label: String) {
    SEEDLING(1, "育苗"),
    TRANSPLANT(2, "移栽"),
    HARVEST(3, "采收"),
    SUNDRY(4, "曝晒"),
    SEAL(5, "封藏"),
}

/** 判定误差码：0 成功，其余对应一类非法含水率。 */
object StepErr {
    const val OK = 0
    const val ERR_NAN = 1
    const val ERR_NEGATIVE = 2
    const val ERR_OVER_100 = 3
}

/** 含水率上界（百分数）：超过 100% 视为录入错误。 */
const val MOISTURE_MAX = 100.0

/** 含水率下界（百分数）：低于 0 不合法。 */
const val MOISTURE_MIN = 0.0

/** 相邻两阶的分界含水率（百分数）：60 / 45 / 30 / 12。 */
const val BOUND_60 = 60.0
const val BOUND_45 = 45.0
const val BOUND_30 = 30.0
const val BOUND_12 = 12.0

/** 判定规格：四条分界与上下界可注入，默认值与包内常量一致。 */
data class StepSpec(
    val boundHigh: Double = BOUND_60,
    val boundMidHigh: Double = BOUND_45,
    val boundMidLow: Double = BOUND_30,
    val boundLow: Double = BOUND_12,
    val moistureMax: Double = MOISTURE_MAX,
    val moistureMin: Double = MOISTURE_MIN,
)

/** 校验问题记录：code 对齐 StepErr，detail 为人读说明。 */
data class StepIssue(
    val code: Int,
    val detail: String,
)

/** 阶段区间描述：下界闭区间、上界开区间，供上层展示某阶覆盖的含水率范围。 */
data class StageRange(
    val stage: BedStage,
    val lower: Double,
    val upper: Double,
    val lowerInclusive: Boolean,
    val upperInclusive: Boolean,
)

/** 原始入参：moisture 为含水率百分数，batchId 仅作批次标记，不参与判定。 */
data class StepInput(
    val moisture: Double,
    val batchId: String = "",
)

/**
 * 判定状态：ok 为 false 时 stage 回落为 null，其余字段保持确定值。
 * boundary 标记含水率是否恰好落在四条分界之一，便于上层复核临界归属。
 */
data class StepState(
    val ok: Boolean,
    val errorCode: Int,
    val message: String,
    val moisture: Double,
    val stage: BedStage?,
    val boundary: Boolean,
    val batchId: String,
) {
    companion object {
        /** 空态工厂：stage 为 null、boundary 为 false，原始含水率尽量保留。 */
        fun empty(input: StepInput?): StepState = StepState(
            ok = false,
            errorCode = StepErr.ERR_NAN,
            message = "尚未判定",
            moisture = input?.moisture ?: 0.0,
            stage = null,
            boundary = false,
            batchId = input?.batchId ?: "",
        )
    }
}

/** 单阶汇总：阶段、批次数与占比，供上层按阶展示分布。 */
data class StageSummary(
    val stage: BedStage,
    val count: Int,
    val ratio: Double,
)

/** 阶段顺序目录：按由湿到干的进程顺序固定排列，展示与排序统一取这里。 */
object StageOrder {
    val ordered: List<BedStage> = listOf(
        BedStage.SEEDLING,
        BedStage.TRANSPLANT,
        BedStage.HARVEST,
        BedStage.SUNDRY,
        BedStage.SEAL,
    )
}

/** 宿主动作 sealed：上层把判定意图封装成动作，宿主只消费动作并回状态。 */
sealed class StepAction {
    /** 判定单批含水率。 */
    data class Classify(val input: StepInput) : StepAction()

    /** 批量判定含水率列表。 */
    data class ClassifyAll(val inputs: List<StepInput>) : StepAction()

    /** 重置到空态：无参 data object，不带括号。 */
    data object Reset : StepAction()
}
