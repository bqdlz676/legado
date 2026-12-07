package io.legado.app.core.host.cutblank

/**
 * 切口空态包：页数为 0、档数为 0、档宽非法三种空态各出稳定文案键与建议，纯 JVM 纯整数，本包独立声明。
 */

/** 空态原因：NONE 无空态；NO_PAGES 页数为零；NO_TIERS 档数为零；BAD_WIDTH 档宽为零。 */
enum class BlankReason {
    NONE,
    NO_PAGES,
    NO_TIERS,
    BAD_WIDTH,
}

/**
 * 空态诊断报告（全部整数，禁 null）。
 *
 * @property reason 收口原因枚举；壳层只按 reasonKey 翻文案，不自行判断。
 * @property reasonKey 文案键，稳定不变。
 * @property adviceKey 建议键，对应壳层可执行动作。
 * @property nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟。
 */
data class BlankReport(
    val pages: Int,
    val tiers: Int,
    val width: Int,
    val reason: BlankReason,
    val reasonKey: String,
    val adviceKey: String,
    val nowMs: Long,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [CutblankHost]。 */
sealed interface BlankEvent {

    /** 按页数、档数、档宽诊断空态；负值落 Failed。 */
    data class Inspect(
        val pages: Int,
        val tiers: Int,
        val width: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空诊断报告（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：READY 正常；NARROW 档宽偏窄；NO_PAGES 页数为零；NO_TIERS 档数为零；BAD_WIDTH 档宽为零；INVALID 入参非法。 */
enum class BlankMark {
    READY,
    NARROW,
    NO_PAGES,
    NO_TIERS,
    BAD_WIDTH,
    INVALID,
}

/** 宿主显式四态：Ready 装配正常；Degraded 档宽偏窄；Empty 三种空态之一；Failed 入参非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
