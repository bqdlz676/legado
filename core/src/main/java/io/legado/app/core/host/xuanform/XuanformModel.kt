package io.legado.app.core.host.xuanform

/**
 * 宣纸墨滴扩散形态模型：采样环（半径、不透明度）→ 扩散形态（边缘锐度、外晕半径、中心浓度）。
 *
 * 为什么取整数口径：渲染参数先落整数档位再由壳层换算像素，浮点中间值会让同一采样环两次落模漂移；
 * 适用条件：半径为采样环格数、不透明度为 0..100 百分比，超出范围一律回错误码，不在模型内抛异常。
 */

/** 扩散归因：READY 成形正常；RADIUS_ZERO 半径为零；OPACITY_ZERO 不透明度为零；FAINT 极淡；WIDE 极散；INVALID 入参非法。 */
enum class FormReason {
    READY,
    RADIUS_ZERO,
    OPACITY_ZERO,
    FAINT,
    WIDE,
    INVALID,
}

/**
 * 扩散形态结论（全部整数，禁 null 兜底）。
 *
 * @property reason 扩散归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常成形。
 * @property radius 采样环半径（入参原值）。
 * @property opacity 不透明度（入参原值，百分比）。
 * @property edgeSharpness 边缘锐度 0..100：半径越小、墨越饱，边缘越利。
 * @property haloRadius 外晕半径（格）：主环之外洇开的一圈。
 * @property centerConcentration 中心浓度 0..100：环心积墨程度。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val radius: Int,
    val opacity: Int,
    val edgeSharpness: Int,
    val haloRadius: Int,
    val centerConcentration: Int,
)

/** 事件封闭集合：壳层发动作，扩散规则收口在 [XuanformHost]。 */
sealed interface FormEvent {

    /** 按采样环半径、不透明度推扩散形态；非法落 Failed，命中空态落 Empty，过淡/过散落 Degraded。 */
    data class Inspect(
        val radius: Int,
        val opacity: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空形态结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 成形；RADIUS_ZERO 半径零；OPACITY_ZERO 不透明零；FAINT 极淡；WIDE 极散；INVALID 非法。 */
enum class FormMark {
    READY,
    RADIUS_ZERO,
    OPACITY_ZERO,
    FAINT,
    WIDE,
    INVALID,
}

/** 宿主显式四态：Ready 成形；Degraded 过淡或过散；Empty 零值；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
