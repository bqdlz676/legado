package io.legado.app.core.host.orchidleaf

/**
 * 兰叶纹压印包：叶数与本宽推算单叶宽与交错间距，纯 JVM 纯整数，本包独立声明，不引用其他宿主包。
 */

/**
 * 兰叶排布测算结果（全部整数，禁 null 兜底）。
 *
 * @property leafCount 叶数（入参原值）。
 * @property pageWidth 本宽（入参原值）。
 * @property leafWidth 单叶宽（本宽 / 叶数，整数商）。
 * @property spacing 交错间距（单叶宽 / 2，错半排所得隙宽，整数商）。
 * @property needTrim 是否需减叶（间距 < 3）。
 * @property advisedLeaves 建议叶数（需减叶时按目标间距 3 回推，下限 1）。
 */
data class LeafResult(
    val leafCount: Int,
    val pageWidth: Int,
    val leafWidth: Int,
    val spacing: Int,
    val needTrim: Boolean,
    val advisedLeaves: Int,
)

/** 事件封闭集合：壳层发动作，排布规则收口在 [OrchidLeafHost]。 */
sealed interface LeafEvent {

    /** 按叶数与本宽测算；负值落 Failed，叶数或本宽为 0 落 Empty。 */
    data class Measure(
        val leafCount: Int,
        val pageWidth: Int,
        val nowMs: Long,
    ) : LeafEvent

    /** 复位：清空测算结果（累计统计不清零）。 */
    data object Reset : LeafEvent
}

/** 收口标记：READY 间距合规；TRIM 需减叶；LEAF_ZERO 叶数为零；WIDTH_ZERO 本宽为零；INVALID 入参非法。 */
enum class LeafMark {
    READY,
    TRIM,
    LEAF_ZERO,
    WIDTH_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 间距合规；Degraded 排布过密待减叶；Empty 叶数或本宽为零；Failed 入参非法。 */
sealed interface LeafStage {

    data object Ready : LeafStage

    data object Degraded : LeafStage

    data object Empty : LeafStage

    data object Failed : LeafStage
}
