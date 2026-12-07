package io.legado.app.core.host.lotuspod

/**
 * 莲纹压印·瓣距排布模型：瓣数与花径推每瓣角、瓣长与是否需双层，纯 JVM 纯整数。
 *
 * 为什么阈值写成 25 度：单瓣夹角大于 25 度时单层铺不满花面，需补一层；用整数角度比较避免浮点。
 */

/** 瓣距归因：READY 单层可铺；PETAL_ZERO 瓣数为零；DOUBLE_NEEDED 需双层；INVALID 入参非法。 */
enum class PodReason {
    READY,
    PETAL_ZERO,
    DOUBLE_NEEDED,
    INVALID,
}

/**
 * 瓣距结论（全部整数，禁 null 兜底）。
 *
 * @property reason 瓣距归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出莲纹单层花面。
 * @property petalCount 瓣数（入参原值）。
 * @property flowerDiameter 花径（入参原值）。
 * @property perPetalAngle 每瓣夹角（度，360 整除瓣数）。
 * @property angleRemainder 角度分摊余数（360 对瓣数取模）。
 * @property petalLength 瓣长（花径取半，整数商）。
 * @property needDouble 是否需双层（每瓣角 >25 度）。
 * @property advisedCount 单层铺满意味的最少瓣数（角度 ≤25 度的向上取整瓣数）。
 */
data class PodResolution(
    val reason: PodReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val petalCount: Int,
    val flowerDiameter: Int,
    val perPetalAngle: Int,
    val angleRemainder: Int,
    val petalLength: Int,
    val needDouble: Boolean,
    val advisedCount: Int,
)

/** 事件封闭集合：壳层发动作，瓣距规则收口在 [LotuspodHost]。 */
sealed interface PodEvent {

    /** 按瓣数、花径收口；负值落 Failed，瓣数为零落 Empty，夹角超 25 度落 Degraded。 */
    data class Inspect(
        val petalCount: Int,
        val flowerDiameter: Int,
        val nowMs: Long,
    ) : PodEvent

    /** 复位：清空瓣距结论（累计统计不清零）。 */
    data object Reset : PodEvent
}

/** 收口标记：READY 单层；PETAL_ZERO 瓣数为零；DOUBLE_NEEDED 需双层；INVALID 入参非法。 */
enum class PodMark {
    READY,
    PETAL_ZERO,
    DOUBLE_NEEDED,
    INVALID,
}

/** 宿主显式四态：Ready 单层可铺；Degraded 需双层；Empty 瓣数为零；Failed 入参非法。 */
sealed interface PodStage {

    data object Ready : PodStage

    data object Degraded : PodStage

    data object Empty : PodStage

    data object Failed : PodStage
}
