package io.legado.app.core.host.saddlestep

// 脚力分阶包（saddlestep）：按日行里程把驿马脚力切成五档，
// 给出四档里程边界与落阶判定。纯 JVM 分阶，非法里程以错误码返回，不抛异常。

/**
 * 五档脚力枚举。
 * 边界口径写死：下界含入本档、上界为开区间——日里程达到某档下限即归入该档。
 * 理由：里程跨过下限就证明脚力已进入该档能力区间，就高归阶可避免临界里程被低估；
 * 上界不含本档，是为了让相邻两档在边界上只有唯一归属，不重复计数。
 *
 * @param label 档位汉文名
 * @param lowerKm 档下界（含），单位公里/日
 * @param upperKm 档上界（不含），无穷大表示飞递无上界
 */
enum class StepBand(
    val label: String,
    val lowerKm: Double,
    val upperKm: Double
) {
    /** 缓行：日均不足 30 公里，代步驮载节奏。 */
    HOBBLE("缓行", 0.0, 30.0),

    /** 常行：30 公里起至 60 公里，常规驿路行进。 */
    STEADY("常行", 30.0, 60.0),

    /** 疾行：60 公里起至 100 公里，加急传递。 */
    TROT("疾行", 60.0, 100.0),

    /** 驰驿：100 公里起至 150 公里，驿传换马接力。 */
    EXPRESS("驰驿", 100.0, 150.0),

    /** 飞递：150 公里以上，极限急递，无上界。 */
    FLY("飞递", 150.0, Double.POSITIVE_INFINITY);
}

/** 分阶结果码：OK 为落阶成功，其余为里程非法情形。 */
enum class StepCode {
    /** 里程有效并已落阶。 */
    OK,

    /** 里程为负：脚力里程不可能为负，单独成码便于上层剔除。 */
    NEGATIVE_MILEAGE,

    /** 里程为 NaN：入参未填或计算残留，按非法处理。 */
    NAN_MILEAGE,

    /** 里程为无穷大：超出可度量范围，不参与落阶。 */
    INFINITE_MILEAGE
}

/** 分阶状态：落档结果连同原始里程与边界口径一并带出，便于上层复核归属。 */
data class StepState(
    val band: StepBand?,
    val mileageKm: Double,
    val lowerKm: Double,
    val upperKm: Double,
    val code: StepCode,
    val message: String
)

/**
 * 档位随行建议。
 * relayEveryKm 为建议换马里程间隔：档位越快，体力消耗越大，换马间隔越短；
 * paceLabel 为步速汉文描述，suggestion 为一句随行提示。
 */
data class StepAdvice(
    val band: StepBand,
    val relayEveryKm: Double,
    val paceLabel: String,
    val suggestion: String
)

/** 边界记录：四个相邻档位分界里程，便于直查某个值是否压线。 */
data class StepBoundary(
    val name: String,
    val mileageKm: Double
)

/**
 * 档位画像：中位里程、换马间隔与步速打包。
 * 为什么单独建画像：建议表面向随行操作，画像面向排班预估，两类视图各取字段。
 */
data class StepProfile(
    val band: StepBand,
    val medianKm: Double,
    val relayEveryKm: Double,
    val paceLabel: String
)

/** 分阶边界表：四档边界值集中维护，与枚举上下界保持同一套口径。 */
object StepTable {
    /** 相邻档分界里程（公里/日）。 */
    val boundaries: List<StepBoundary> = listOf(
        StepBoundary("常行下界", 30.0),
        StepBoundary("疾行下界", 60.0),
        StepBoundary("驰驿下界", 100.0),
        StepBoundary("飞递下界", 150.0)
    )

    /** 边界数值集合，供压线判定直接比对。 */
    fun boundaryValues(): List<Double> = boundaries.map { it.mileageKm }
}

/** 事件契约：一次里程分阶被提交，或状态复位。 */
sealed class StepEvent {
    /** 里程被提交分阶。 */
    data class MileageSubmitted(val mileageKm: Double) : StepEvent()

    /** 状态复位。 */
    data object Reset : StepEvent()
}

/** 宿主动作：提交里程分阶，或复位。 */
sealed class StepHostAction {
    /** 提交日行里程。 */
    data class Classify(val mileageKm: Double) : StepHostAction()

    /** 复位。 */
    data object Reset : StepHostAction()
}
