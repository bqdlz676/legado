package io.legado.app.core.host.slakepitstep

// 本包只做石灰煅烧的分阶注记：按窑温把一次烧成分到五个工艺阶，
// 给出四档窑温边界、落阶判定、建议停留时长与热工分区；不涉及窑器、
// 窑具与窑变门类。纯 JVM 口径：无平台依赖、无随机、无系统钟。

/** 煅烧五阶：采石备料、装窑封窑、点火升温、高温煅烧、烧成出灰。 */
enum class SlakepitStep(val label: String) {
    /** 采石：露天备料，窑内维持常温。 */
    QUARRY("采石"),

    /** 装窑：石料入窑砌筑，窑体渐热但未点火。 */
    LOADING("装窑"),

    /** 点火：明火起燃，温度越过点火阈。 */
    IGNITION("点火"),

    /** 煅烧：高温区持续保温，石灰石分解。 */
    CALCINATION("煅烧"),

    /** 出灰：烧成卸出，温区越过煅烧上限。 */
    DISCHARGE("出灰")
}

/** 热工分区：按热量状态归类，与工艺阶一一对应但口径不同，便于看火判断走势。 */
enum class HeatZone(val label: String) {
    /** 常温区：未点火或备料状态。 */
    AMBIENT("常温"),

    /** 升温区：明火带动温度上行。 */
    RISING("升温"),

    /** 保温区：高温段持续分解，温度趋稳。 */
    SOAKING("保温"),

    /** 冷却区：烧成后降温卸灰。 */
    COOLING("冷却")
}

/** 判定错误码：非法温值落确定码，不抛异常。 */
sealed class SlakepitCode {
    /** 温度有效，落阶成立。 */
    data object Ok : SlakepitCode()

    /** 温度为 NaN：读数缺失，无法与任何边界比较。 */
    data object InvalidTemperature : SlakepitCode()

    /** 温度越出合理量程（负温或超高温），本口径不外推。 */
    data object OutOfRange : SlakepitCode()
}

/** 输入规格：只取窑内温度，单位摄氏度。 */
data class SlakepitStepSpec(val temperatureC: Double)

/** 落阶结果：命中阶位、温区边界、建议停留时长、热工分区与错误码一并带回。 */
data class SlakepitStepResult(
    val step: SlakepitStep,
    val temperatureC: Double,
    val bandLow: Double,
    val bandHigh: Double,
    val suggestedHoldMin: Long,
    val heatZone: HeatZone,
    val stageIndex: Int,
    val bandPosition: Double,
    val fuelLoad: Double,
    val code: SlakepitCode
)

/** 宿主状态机：空闲 → 已落阶 / 失败态。 */
sealed class SlakepitStepState {
    /** 尚未收到温度读数。 */
    data object Idle : SlakepitStepState()

    /** 落阶完成。 */
    data class Ready(val spec: SlakepitStepSpec, val result: SlakepitStepResult) : SlakepitStepState()

    /** 读数非法，携带错误码与原始规格。 */
    data class Failed(val spec: SlakepitStepSpec, val code: SlakepitCode) : SlakepitStepState()
}

/** 宿主可接收的事件。 */
sealed class SlakepitStepEvent {
    /** 提交温度请求落阶判定。 */
    data class Classify(val spec: SlakepitStepSpec) : SlakepitStepEvent()

    /** 复位到空闲态并清空累计。 */
    data object Reset : SlakepitStepEvent()
}

/** 温区常数：四档边界把全程切成五阶；量程上下限兜底异常读数。 */
object SlakepitStepConst {
    /** 采石 / 装窑边界：常温上限，超过即视为窑体已受热。 */
    const val BOUND_QUARRY: Double = 40.0

    /** 装窑 / 点火边界：未点火状态下的窑体温度上限。 */
    const val BOUND_LOADING: Double = 200.0

    /** 点火 / 煅烧边界：明火升温段的上限，越过即进入保温煅烧。 */
    const val BOUND_IGNITION: Double = 600.0

    /** 煅烧 / 出灰边界：主煅烧温区上限，越过视为烧成卸出。 */
    const val BOUND_CALCINATION: Double = 1000.0

    /** 量程下限：窑内温度不会为负，负温按异常读数处理。 */
    const val MIN_TEMP: Double = 0.0

    /** 量程上限：超过此值视为测温失真或超高温，本口径不外推落阶。 */
    const val MAX_TEMP: Double = 2000.0

    /** 采石阶建议停留：备料不计入窑内保温时长。 */
    const val HOLD_QUARRY_MIN: Long = 0L

    /** 装窑阶建议停留：砌筑与封窑所需时长。 */
    const val HOLD_LOADING_MIN: Long = 60L

    /** 点火阶建议停留：明火焙透窑体所需时长。 */
    const val HOLD_IGNITION_MIN: Long = 120L

    /** 煅烧阶建议停留：碳酸钙持续分解的保温时长。 */
    const val HOLD_CALCINATION_MIN: Long = 480L

    /** 出灰阶建议停留：降温卸灰所需时长。 */
    const val HOLD_DISCHARGE_MIN: Long = 180L

    /** 各阶基础燃料负荷：相对单位，随阶段推进逐阶加码。 */
    const val FUEL_LOAD_BASE: Double = 0.4

    /** 燃料负荷阶跃：每进一阶在基础上叠加的相对量。 */
    const val FUEL_LOAD_STEP: Double = 0.15
}
