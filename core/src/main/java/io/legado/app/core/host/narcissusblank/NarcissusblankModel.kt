package io.legado.app.core.host.narcissusblank

/**
 * 水仙纹空态收口模型：瓣数为零、花径非法、花数为零三种空态归到文案键与建议，纯 JVM 纯整数。
 *
 * 为什么三态分键：壳层按文案键取提示语，归并成一键会让建议文案无法对症，故逐态独立。
 */

/** 空态归因：READY 无空态；PETAL_ZERO 瓣数为零；DIAMETER_ILLEGAL 花径非法；FLOWER_ZERO 花数为零；INVALID 入参非法。 */
enum class BlankReason {
    READY,
    PETAL_ZERO,
    DIAMETER_ILLEGAL,
    FLOWER_ZERO,
    INVALID,
}

/**
 * 空态归因结果（全部整数，禁 null 兜底）。
 *
 * @property reason 空态归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落水仙纹。
 * @property blank 是否命中任一空态。
 * @property blankOrdinal 空态序号：1 瓣数为零、2 花径非法、3 花数为零；无空态为 0。
 * @property petalCount 瓣数（入参原值）。
 * @property flowerDiameter 花径（入参原值）。
 * @property flowerCount 花数（入参原值）。
 */
data class BlankResolution(
    val reason: BlankReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val blank: Boolean,
    val blankOrdinal: Int,
    val petalCount: Int,
    val flowerDiameter: Int,
    val flowerCount: Int,
)

/** 事件封闭集合：壳层发动作，归因规则收口在 [NarcissusblankHost]。 */
sealed interface BlankEvent {

    /** 按瓣数、花径、花数归因；负值落 Failed，三类零值各落对应 Empty。 */
    data class Inspect(
        val petalCount: Int,
        val flowerDiameter: Int,
        val flowerCount: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空归因结果（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：READY 正常；PETAL_ZERO 瓣数为零；DIAMETER_ILLEGAL 花径非法；FLOWER_ZERO 花数为零；INVALID 入参非法。 */
enum class BlankMark {
    READY,
    PETAL_ZERO,
    DIAMETER_ILLEGAL,
    FLOWER_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 可出纹；Degraded 预留；Empty 命中空态；Failed 入参非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
