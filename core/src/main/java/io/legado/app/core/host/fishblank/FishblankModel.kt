package io.legado.app.core.host.fishblank

/**
 * 鱼纹压印·空态收口模型：鱼数为零、身长非法、本宽为零三种空态各出文案键与建议，纯 JVM 纯整数。
 *
 * 为什么空态分三类：壳层在落纹前先查三入口，任一入口为空就给对应提示与处置建议；
 * 负输入属非法 Failed，不混入空态；身长超过本宽另记降级，避免长鱼压到界外。
 */

/** 空态归因：READY 齐备；NO_FISH 鱼数为零；BODY_ILLEGAL 身长为零；NO_BOARD 本宽为零；BODY_OVERFLOW 身长过宽；INVALID 入参非法。 */
enum class BlankReason {
    READY,
    NO_FISH,
    BODY_ILLEGAL,
    NO_BOARD,
    BODY_OVERFLOW,
    INVALID,
}

/**
 * 空态结论（全部整数，禁 null 兜底）。
 *
 * @property reason 空态归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否齐备可落纹。
 * @property fishCount 鱼数（入参原值）。
 * @property bodyLength 身长（入参原值）。
 * @property boardWidth 本宽（入参原值）。
 * @property emptyKind 空态序号：0 非空态；1 无鱼；2 身长非法；3 无本宽。
 */
data class BlankResolution(
    val reason: BlankReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val fishCount: Int,
    val bodyLength: Int,
    val boardWidth: Int,
    val emptyKind: Int,
)

/** 事件封闭集合：壳层发动作，空态规则收口在 [FishblankHost]。 */
sealed interface BlankEvent {

    /** 查三入口；负输入落 Failed；三类空态落 Empty；身长过宽落 Degraded。 */
    data class Check(
        val fishCount: Int,
        val bodyLength: Int,
        val boardWidth: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空空态结论（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：READY 齐备；NO_FISH 无鱼；BODY_ILLEGAL 身长非法；NO_BOARD 无本宽；BODY_OVERFLOW 过宽；INVALID 非法。 */
enum class BlankMark {
    READY,
    NO_FISH,
    BODY_ILLEGAL,
    NO_BOARD,
    BODY_OVERFLOW,
    INVALID,
}

/** 宿主显式四态：Ready 齐备；Degraded 过宽；Empty 空态；Failed 入参非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
