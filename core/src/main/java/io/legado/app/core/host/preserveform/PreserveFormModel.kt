package io.legado.app.core.host.preserveform

/**
 * 果料形制模型（纯 JVM 注记，不读系统钟、不做 IO、不碰平台类型）。
 *
 * 工艺口径：以鲜果重、含水率、果径三项入参，推干物质、需糖量、可制果脯量与失水量。
 * 本包只做果脯蜜饯的形制折算注记，绕开制糖四包（sugarcane/sugarmill/syrupboil/molasscask）
 * 与饼饵四包，不反向引用其状态。
 */

/** 形制归因：READY 折算正常；WEIGHT_ZERO 鲜果重为零；MOISTURE_INVALID 含水率越界；
 *  DIAMETER_INVALID 果径越界；NAN_INPUT 入参含非有限值；INVALID 其余非法入参。 */
enum class FormReason {
    READY,
    WEIGHT_ZERO,
    MOISTURE_INVALID,
    DIAMETER_INVALID,
    NAN_INPUT,
    INVALID,
}

/**
 * 形制折算结论（字段全部非空，禁 null 兜底；非法入参也返回确定对象）。
 *
 * @property reason 折算归因，见 [FormReason]。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出果脯量。
 * @property freshWeight 鲜果重（克，入参原值）。
 * @property moisture 含水率（0..1，入参原值）。
 * @property diameter 果径（毫米，入参原值）。
 * @property dryMatter 干物质（克）= 鲜果重 ×（1 − 含水率）。
 * @property sugarNeeded 需糖量（克）= 鲜果重 × 糖比。
 * @property preservedYield 可制果脯量（克）= 干物质 /（1 − 成品含水率）。
 * @property waterLost 失水量（克）= max(0, 鲜果重 − 可制果脯量)。
 * @property advisedWeight 建议投料重（克）：折算异常时回落到基准投料重。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val freshWeight: Double,
    val moisture: Double,
    val diameter: Double,
    val dryMatter: Double,
    val sugarNeeded: Double,
    val preservedYield: Double,
    val waterLost: Double,
    val advisedWeight: Double,
)

/** 事件封闭集合：壳层发动作，形制规则收口在 [PreserveFormHost]。 */
sealed interface FormEvent {

    /** 按鲜果重、含水率、果径折算；零重落 Empty，越界落 Failed，非有限值单独归因。 */
    data class Inspect(
        val freshWeight: Double,
        val moisture: Double,
        val diameter: Double,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空折算结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 正常；WEIGHT_ZERO 空果料；MOISTURE_INVALID 含水率越界；
 *  DIAMETER_INVALID 果径越界；NAN_INPUT 非有限值；INVALID 其余非法。 */
enum class FormMark {
    READY,
    WEIGHT_ZERO,
    MOISTURE_INVALID,
    DIAMETER_INVALID,
    NAN_INPUT,
    INVALID,
}

/** 宿主显式三态：Ready 折算正常；Empty 零值待补；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
