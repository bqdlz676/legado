package io.legado.app.core.host.pomecount

/**
 * 石榴纹果数排布模型：果数与本宽推每果间距、末果余宽与减果判定，纯 JVM 纯整数。
 *
 * 为什么间距按果数均分：本宽均分给每果一格，间距为整数商，余数落末果余宽，
 * 不把余数摊进间距造成小数。
 */

/** 果数归因：READY 间距舒展；CROWDED 过密需减果；EMPTY_ZERO 果数或本宽为零；INVALID 入参非法。 */
enum class CountReason {
    READY,
    CROWDED,
    EMPTY_ZERO,
    INVALID,
}

/**
 * 果数排布结论（全部整数，禁 null 兜底）。
 *
 * @property reason 果数归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常铺石榴果纹。
 * @property fruitCount 果数（入参原值）。
 * @property width 本宽（入参原值）。
 * @property spacing 每果间距 = 本宽 / 果数（整数商）。
 * @property leftover 末果余宽 = 本宽 % 果数。
 * @property needReduce 是否需减果（间距 < 6）。
 */
data class CountResolution(
    val reason: CountReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val fruitCount: Int,
    val width: Int,
    val spacing: Int,
    val leftover: Int,
    val needReduce: Boolean,
)

/** 事件封闭集合：壳层发动作，排布规则收口在 [PomecountHost]。 */
sealed interface CountEvent {

    /** 按果数、本宽收口；负值落 Failed，任一为零落 Empty，过密落 Degraded。 */
    data class Inspect(
        val fruitCount: Int,
        val width: Int,
        val nowMs: Long,
    ) : CountEvent

    /** 复位：清空排布结论（累计统计不清零）。 */
    data object Reset : CountEvent
}

/** 收口标记：READY 舒展；CROWDED 需减果；EMPTY_ZERO 零值；INVALID 入参非法。 */
enum class CountMark {
    READY,
    CROWDED,
    EMPTY_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 舒展；Degraded 过密；Empty 零值；Failed 入参非法。 */
sealed interface CountStage {

    data object Ready : CountStage

    data object Degraded : CountStage

    data object Empty : CountStage

    data object Failed : CountStage
}
