package io.legado.app.core.host.butterblank

/**
 * 蝶纹空态兜底包：翼展为零、脉数非法、翼宽为零三种空态收口为文案键与建议，
 * 纯 JVM 纯整数，本包独立声明，不引用其他宿主包。
 */

/**
 * 空态收口结果（全部整数与稳定文案键，禁 null 兜底）。
 *
 * @property wingspan 翼展入参原值。
 * @property veinCount 脉数入参原值。
 * @property wingWidth 翼宽入参原值。
 * @property copyKey 本次收口对应的文案键。
 * @property advice 本次收口对应的处置建议。
 * @property matched 收口标记。
 */
data class BlankResult(
    val wingspan: Int,
    val veinCount: Int,
    val wingWidth: Int,
    val copyKey: String,
    val advice: String,
    val matched: BlankMark,
)

/** 事件封闭集合：壳层发动作，空态判定规则收口在 [ButterblankHost]。 */
sealed interface BlankEvent {

    /** 按翼展、脉数、翼宽收口空态；负翼展或负翼宽落 Failed。 */
    data class Resolve(
        val wingspan: Int,
        val veinCount: Int,
        val wingWidth: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空收口结果（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：READY 数据齐备；VEIN_MISSING 脉数暂缺降级；SPAN_ZERO 翼展为零；VEIN_ILLEGAL 脉数非法；WIDTH_ZERO 翼宽为零；INVALID 入参非法。 */
enum class BlankMark {
    READY,
    VEIN_MISSING,
    SPAN_ZERO,
    VEIN_ILLEGAL,
    WIDTH_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 数据齐备；Degraded 脉数暂缺；Empty 三类空态；Failed 入参非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
