package io.legado.app.core.host.watermillform

/**
 * 水轮形制模型：只做水力机械工艺注记，不驱动真实设备。
 * 口径：输入轮径 / 水头 / 流量，推算转速、输出功率、日磨面量；
 * 越界一律返回错误码对象，不抛异常；任何除法前都先防零。
 */

/** 清水密度 1000 kg/m³；重力加速度 9.81 m/s²；旧式水轮综合效率取 0.72，预留损耗余量。 */
private const val WATER_DENSITY = 1000.0
private const val GRAVITY = 9.81
private const val WHEEL_EFFICIENCY = 0.72

/** 每日有效运转折 10 个时辰；每千瓦时出粉 0.85 kg，仅作横向比较的工艺注记系数。 */
private const val DAILY_HOURS = 10.0
private const val FLOUR_KG_PER_KWH = 0.85

/** 效率折损：未被水轮接住的水力在水斗溅落与轴承摩擦中耗散，用于拆分可用功率与出力。 */
private const val HYDRAULIC_LOSS_RATIO = 1.0 - WHEEL_EFFICIENCY

/** 参数取值上下界：轮径 0.5–10 m，水头 0.1–30 m，流量 0.001–5 m³/s；越界即判废，不外推。 */
internal object FormBound {
    const val DIAMETER_MIN = 0.5
    const val DIAMETER_MAX = 10.0
    const val HEAD_MIN = 0.1
    const val HEAD_MAX = 30.0
    const val FLOW_MIN = 0.001
    const val FLOW_MAX = 5.0

    /** 水头贴边带宽：距下限不足一成即判 Degraded，水太薄，结果只可参考。 */
    const val MARGINAL_HEAD_SLACK = 0.1

    /** 工况分级阈值位置：两成以下低水头，七成以上高水头，流量七成以上大流量。 */
    const val PROFILE_LOW_POS = 0.2
    const val PROFILE_HIGH_POS = 0.7
}

/** 错误码：用枚举而非异常，便于上层按码分流；新增档位只加一项，不改调用方签名。 */
enum class FormCode {
    Ok,
    DiameterInvalid,
    HeadInvalid,
    FlowInvalid,
    NaNDetected,
    OutOfBounds
}

/** 工况分级：按水头与流量的相对高低归四类，供注记展示，不参与推算公式。 */
enum class FormProfile {
    HighHead,
    LowHead,
    HighFlow,
    Balanced
}

/** 形制输入：三个水力参数全部双精度；调用方负责把单位换算到米、米、立方米每秒。 */
data class WheelSpec(
    val diameterM: Double,
    val headM: Double,
    val flowM3s: Double
)

/**
 * 计算成功态：转速 rpm、轮缘线速 m/s、出力 W、折损 W、转矩 N·m、日磨面量 kg/日。
 * 字段只读，保证同一入参可复算；折损与转矩单列，便于对照水力可用能与实际出力。
 */
data class WheelComputed(
    val spec: WheelSpec,
    val rpm: Double,
    val rimSpeedMps: Double,
    val powerWatts: Double,
    val lossWatts: Double,
    val torqueNm: Double,
    val headPressureKpa: Double,
    val dailyFlourKg: Double,
    val profile: FormProfile
)

/** 结果密封类：成功携带数值，失败携带错误码与可读理由；全链路不返回 null。 */
sealed class FormResult {
    data class Success(val computed: WheelComputed) : FormResult()
    data class Rejected(val code: FormCode, val reason: String) : FormResult()
}

/** 宿主对外状态：Ready 已出值；Degraded 参数勉强可算但偏离常模；Empty 尚无输入；Failed 判废。 */
sealed class FormState {
    object Idle : FormState()
    data class Ready(val computed: WheelComputed) : FormState()
    data class Degraded(val computed: WheelComputed) : FormState()
    data class Empty(val note: String) : FormState()
    data class Failed(val code: FormCode, val reason: String) : FormState()
}

/** 宿主动作：Evaluate 触发一次形制推算；Inspect 只回看最近结果；Reset 回到空态。 */
sealed class FormAction {
    data class Evaluate(val spec: WheelSpec) : FormAction()
    object Inspect : FormAction()
    object Reset : FormAction()
}
