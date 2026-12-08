package io.legado.app.core.host.orchidblank

/**
 * 兰叶纹空态包：叶数为零、叶长非法、本宽为零三种空态收口文案与建议，纯 JVM，不引用其他宿主包。
 */

/** 空态种类：NONE 收口正常；LEAF_ZERO 叶数为零；LENGTH_ILLEGAL 叶长非法；WIDTH_ZERO 本宽为零。 */
enum class BlankKind {
    NONE,
    LEAF_ZERO,
    LENGTH_ILLEGAL,
    WIDTH_ZERO,
}

/**
 * 空态收口结果（禁 null 兜底，文案键与建议键均为稳定字符串）。
 *
 * @property blankKind 命中的空态种类。
 * @property copyKey 展示文案键；正常态为空串。
 * @property advice 补救建议键；正常态为空串。
 * @property leafCount 叶数入参原值。
 * @property leafLength 叶长入参原值。
 * @property pageWidth 本宽入参原值。
 * @property nowMs 事件时间戳（入参透传，不取系统钟）。
 */
data class BlankResult(
    val blankKind: BlankKind,
    val copyKey: String,
    val advice: String,
    val leafCount: Int,
    val leafLength: Int,
    val pageWidth: Int,
    val nowMs: Long,
)

/** 事件封闭集合：壳层发动作，空态规则收口在 [OrchidBlankHost]。 */
sealed interface BlankEvent {

    /** 核查一组叶数、叶长、本宽；负值落 Failed，零值按种类落 Empty 或 Failed。 */
    data class Inspect(
        val leafCount: Int,
        val leafLength: Int,
        val pageWidth: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空收口结果（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：NONE 正常；LEAF_ZERO 叶数为零；LENGTH_ILLEGAL 叶长非法；WIDTH_ZERO 本宽为零；INVALID 入参非法。 */
enum class BlankMark {
    NONE,
    LEAF_ZERO,
    LENGTH_ILLEGAL,
    WIDTH_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 核查通过；Degraded 预留；Empty 可补救空态；Failed 入参非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
