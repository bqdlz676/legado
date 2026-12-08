package io.legado.app.core.host.apricotblank

/**
 * 杏花纹压印空态归因模型：瓣数为零 / 花径非法 / 花数为零三种空态收口文案键与建议键，纯 JVM 纯整数。
 *
 * 为什么单包归因：壳层只需一个入口判断该不该展示空态提示，三种空态的优先级在此固定。
 */

/** 空态归因：READY 无空态；PETAL_ZERO 瓣数为零；DIAMETER_ILLEGAL 花径非法；COUNT_ZERO 花数为零；INVALID 入参非法。 */
enum class BlankReason {
    READY,
    PETAL_ZERO,
    DIAMETER_ILLEGAL,
    COUNT_ZERO,
    INVALID,
}

/**
 * 空态结论（全部整数，禁 null 兜底）。
 *
 * @property reason 空态归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否无空态可正常出纹。
 * @property petalCount 瓣数（入参原值）。
 * @property flowerDiameter 花径（入参原值）。
 * @property flowerCount 花数（入参原值）。
 */
data class BlankResolution(
    val reason: BlankReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val petalCount: Int,
    val flowerDiameter: Int,
    val flowerCount: Int,
)

/** 事件封闭集合：壳层发动作，空态规则收口在 [ApricotblankHost]。 */
sealed interface BlankEvent {

    /** 按瓣数、花径、花数归因；非法负值落 Failed，命中空态落 Empty，其余落 Ready。 */
    data class Inspect(
        val petalCount: Int,
        val flowerDiameter: Int,
        val flowerCount: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空归因结论（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：READY 无空态；PETAL_ZERO 瓣数为零；DIAMETER_ILLEGAL 花径非法；COUNT_ZERO 花数为零；INVALID 非法。 */
enum class BlankMark {
    READY,
    PETAL_ZERO,
    DIAMETER_ILLEGAL,
    COUNT_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 无空态；Degraded 本包不使用；Empty 命中空态；Failed 入参非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
