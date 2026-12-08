package io.legado.app.core.host.fishscale

/**
 * 鱼纹压印·鱼数排布模型：鱼数与本宽推单鱼宽、间距、是否需减鱼，纯 JVM 纯整数。
 *
 * 为什么间距按槽位四分：本宽除以鱼数得每鱼槽位，鱼宽取槽位四分之三，余出的四分之一为缝；
 * 缝小于 4 即排得过密，建议减鱼到每槽最少一鱼加一缝。除法前先判鱼数为零。
 */

/** 排布归因：READY 排布宽松；NO_FISH 鱼数为零；CROWDED 间距过密；INVALID 入参非法。 */
enum class ScaleReason {
    READY,
    NO_FISH,
    CROWDED,
    INVALID,
}

/**
 * 排布结论（全部整数，禁 null 兜底）。
 *
 * @property reason 排布归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落纹不挤缝。
 * @property fishCount 鱼数（入参原值）。
 * @property boardWidth 本宽（入参原值）。
 * @property slot 每鱼槽位（本宽 / 鱼数 的整数商）。
 * @property fishWidth 单鱼宽（槽位 * 3 / 4 的整数商）。
 * @property spacing 鱼间距（槽位 - 鱼宽）。
 * @property needReduce 是否需减鱼（间距 <4）。
 * @property advisedCount 建议鱼数（本宽 / 单槽最少宽度）。
 */
data class ScaleResolution(
    val reason: ScaleReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val fishCount: Int,
    val boardWidth: Int,
    val slot: Int,
    val fishWidth: Int,
    val spacing: Int,
    val needReduce: Boolean,
    val advisedCount: Int,
)

/** 事件封闭集合：壳层发动作，排布规则收口在 [FishscaleHost]。 */
sealed interface ScaleEvent {

    /** 按鱼数、本宽排布；负值或本宽为零落 Failed，鱼数为零落 Empty，过密落 Degraded。 */
    data class Layout(
        val fishCount: Int,
        val boardWidth: Int,
        val nowMs: Long,
    ) : ScaleEvent

    /** 复位：清空排布结论（累计统计不清零）。 */
    data object Reset : ScaleEvent
}

/** 收口标记：READY 宽松；NO_FISH 无鱼；CROWDED 过密；INVALID 非法。 */
enum class ScaleMark {
    READY,
    NO_FISH,
    CROWDED,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 过密；Empty 无鱼；Failed 入参非法。 */
sealed interface ScaleStage {

    data object Ready : ScaleStage

    data object Degraded : ScaleStage

    data object Empty : ScaleStage

    data object Failed : ScaleStage
}
