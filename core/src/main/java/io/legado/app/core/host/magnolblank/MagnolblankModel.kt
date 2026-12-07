package io.legado.app.core.host.magnolblank

/**
 * 玉兰纹空态分诊模型：瓣数为零、花径非法、花数为零三类空态归并文案键与建议，纯 JVM 纯整数。
 *
 * 为什么分诊只出键不出文案：壳层按语种取提示语，核心不绑死字面文本，便于多语接线。
 */

/** 空态归因：NONE 无空态；PETAL_ZERO 瓣数为零；DIAMETER_INVALID 花径非法；FLOWER_ZERO 花数为零；DOUBLE_BLANK 瓣数花数双空；INVALID 入参非法。 */
enum class BlankReason {
    NONE,
    PETAL_ZERO,
    DIAMETER_INVALID,
    FLOWER_ZERO,
    DOUBLE_BLANK,
    INVALID,
}

/**
 * 空态分诊结论（全部整数与稳定键，禁 null 兜底）。
 *
 * @property reason 空态归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否非空且可落纹。
 * @property petalCount 瓣数（入参原值）。
 * @property flowerDiameter 花径（入参原值）。
 * @property flowerCount 花数（入参原值）。
 * @property hitCode 空态命中码：0 无命中；1 瓣数零；2 花径非法；3 花数零；4 双空；9 非法。
 */
data class BlankResolution(
    val reason: BlankReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val petalCount: Int,
    val flowerDiameter: Int,
    val flowerCount: Int,
    val hitCode: Int,
)

/** 事件封闭集合：壳层发动作，空态规则收口在 [MagnolblankHost]。 */
sealed interface BlankEvent {

    /** 按瓣数、花径、花数分诊；负值计数落 Failed，单空落 Empty，双空落 Degraded。 */
    data class Inspect(
        val petalCount: Int,
        val flowerDiameter: Int,
        val flowerCount: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空分诊结论（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：NONE 无空态；PETAL_ZERO 瓣数零；DIAMETER_INVALID 花径非法；FLOWER_ZERO 花数零；DOUBLE_BLANK 双空；INVALID 非法。 */
enum class BlankMark {
    NONE,
    PETAL_ZERO,
    DIAMETER_INVALID,
    FLOWER_ZERO,
    DOUBLE_BLANK,
    INVALID,
}

/** 宿主显式四态：Ready 非空；Degraded 双空待补；Empty 单空；Failed 入参非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
