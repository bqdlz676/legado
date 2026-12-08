package io.legado.app.core.host.peachform

/**
 * 桃纹压印果形配比模型：果宽与果高推高宽比（千分比）、是否过扁与建议果高，纯 JVM 纯整数。
 *
 * 为什么用千分比：高宽比常落在八成上下，乘 1000 取整可避开小数，阈值 800 即 0.800。
 */

/** 配比归因：READY 果形正常；WIDTH_ZERO 果宽为零；HEIGHT_ZERO 果高为零；FLAT 过扁；INVALID 入参非法。 */
enum class FormReason {
    READY,
    WIDTH_ZERO,
    HEIGHT_ZERO,
    FLAT,
    INVALID,
}

/**
 * 配比结论（全部整数，禁 null 兜底）。
 *
 * @property reason 配比归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出桃纹果形。
 * @property fruitWidth 果宽（入参原值）。
 * @property fruitHeight 果高（入参原值）。
 * @property ratioPerMille 高宽比千分比 = 果高 * 1000 / 果宽（整数商）。
 * @property flat 是否过扁（千分比 < 800）。
 * @property suggestedHeight 建议果高：过扁时取果宽 * 800 / 1000，正常时维持现状。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val fruitWidth: Int,
    val fruitHeight: Int,
    val ratioPerMille: Int,
    val flat: Boolean,
    val suggestedHeight: Int,
)

/** 事件封闭集合：壳层发动作，配比规则收口在 [PeachformHost]。 */
sealed interface FormEvent {

    /** 按果宽、果高配比；负值落 Failed，果宽/果高为零落 Empty，过扁落 Degraded。 */
    data class Inspect(
        val fruitWidth: Int,
        val fruitHeight: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空配比结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 正常；WIDTH_ZERO 果宽为零；HEIGHT_ZERO 果高为零；FLAT 过扁；INVALID 非法。 */
enum class FormMark {
    READY,
    WIDTH_ZERO,
    HEIGHT_ZERO,
    FLAT,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 过扁；Empty 果宽/果高为零；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
