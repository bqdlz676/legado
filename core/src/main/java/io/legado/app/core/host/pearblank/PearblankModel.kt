package io.legado.app.core.host.pearblank

/**
 * 梨花纹压印空态收口模型：瓣数为零 / 花径非法 / 花数为零三种空态，统一出文案键与建议，纯 JVM 纯整数。
 *
 * 为什么用原因码：空态来自上游三处输入，壳层只回传整数码，本包内映射稳定文案键，避免跨包引用。
 */

/** 空态归因：PETAL_ZERO 瓣数为零；DIAMETER_INVALID 花径非法；FLOWER_ZERO 花数为零；UNKNOWN 原因码未知。 */
enum class BlankReason {
    PETAL_ZERO,
    DIAMETER_INVALID,
    FLOWER_ZERO,
    UNKNOWN,
}

/**
 * 空态结论（全部整数，禁 null 兜底）。
 *
 * @property reason 空态归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 空态恒不可收口为可用结果。
 * @property code 入参原因码原值。
 */
data class BlankResolution(
    val reason: BlankReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val code: Int,
)

/** 事件封闭集合：壳层发动作，空态规则收口在 [PearblankHost]。 */
sealed interface BlankEvent {

    /** 按原因码收口空态；码 1 瓣数为零、2 花径非法、3 花数为零，其余码落 Failed。 */
    data class Inspect(
        val code: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空空态结论（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：PETAL_ZERO 瓣数为零；DIAMETER_INVALID 花径非法；FLOWER_ZERO 花数为零；UNKNOWN 未知码。 */
enum class BlankMark {
    PETAL_ZERO,
    DIAMETER_INVALID,
    FLOWER_ZERO,
    UNKNOWN,
}

/** 宿主显式四态：Ready 仅初始占位；Degraded 预留；Empty 三类空态；Failed 原因码未知。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
