package io.legado.app.core.host.batwing

/**
 * 蝠翼折纹包：翼展与翼折数推算每折长、翼尖到中线距并判断是否需减折，纯 JVM 纯整数，本包独立声明。
 */

/**
 * 翼折测算结果（全部整数，禁 null 兜底）。
 *
 * @property wingspan 翼展（入参原值）。
 * @property foldCount 翼折数（入参原值）。
 * @property foldLength 每折长（翼展 / 折数，整数商）。
 * @property tipHalfSpan 翼尖到中线距（翼展 / 2）。
 * @property needReduceFolds 是否折数超过上限、需减折。
 * @property advisedFolds 建议保留折数。
 */
data class WingResult(
    val wingspan: Int,
    val foldCount: Int,
    val foldLength: Int,
    val tipHalfSpan: Int,
    val needReduceFolds: Boolean,
    val advisedFolds: Int,
)

/** 事件封闭集合：壳层发动作，测算规则收口在 [BatwingHost]。 */
sealed interface WingEvent {

    /** 按翼展与翼折数测算；非法入参落 Failed，翼展或折数为 0 落 Empty。 */
    data class Measure(
        val wingspan: Int,
        val foldCount: Int,
        val nowMs: Long,
    ) : WingEvent

    /** 复位：清空测算结果（累计统计不清零）。 */
    data object Reset : WingEvent
}

/** 收口标记：READY 折数合规；REDUCE 折数超上限；SPAN_ZERO 翼展为零；FOLD_ZERO 折数为零；INVALID 入参非法。 */
enum class WingMark {
    READY,
    REDUCE,
    SPAN_ZERO,
    FOLD_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 折纹合规；Degraded 折数过多待减折；Empty 翼展或折数为零；Failed 入参非法。 */
sealed interface WingStage {

    data object Ready : WingStage

    data object Degraded : WingStage

    data object Empty : WingStage

    data object Failed : WingStage
}
