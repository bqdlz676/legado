package io.legado.app.core.host.cutreach

/**
 * 拇指可达包：档位与拇指宽推算可触宽、相邻档是否重叠与建议档数，纯 JVM 纯整数，本包独立声明。
 */

/**
 * 可达装配结果（全部整数，禁 null）。
 *
 * @property reachWidth 单档可触宽 = 总宽 / 档数（除零先判）。
 * @property gap 档内余量 = 可触宽 − 拇指宽。
 * @property overlap 相邻档间隙小于 8 判重叠。
 * @property suggestedTiers 按拇指宽加最小间隙反推的建议档数，下限 1。
 */
data class ReachSlot(
    val spanWidth: Int,
    val tierCount: Int,
    val thumbWidth: Int,
    val reachWidth: Int,
    val gap: Int,
    val overlap: Boolean,
    val suggestedTiers: Int,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [CutreachHost]。 */
sealed interface ReachEvent {

    /** 按总宽、档数与拇指宽估可达；非法入参落 Failed，总宽或档数为 0 落 Empty。 */
    data class Reach(
        val spanWidth: Int,
        val tierCount: Int,
        val thumbWidth: Int,
        val nowMs: Long,
    ) : ReachEvent

    /** 复位：清空可达结果（累计统计不清零）。 */
    data object Reset : ReachEvent
}

/** 收口标记：READY 间隙达标；OVERLAP 相邻档重叠；SPAN_ZERO 总宽为零；TIERS_ZERO 档数为零；INVALID 入参非法。 */
enum class ReachMark {
    READY,
    OVERLAP,
    SPAN_ZERO,
    TIERS_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 可达正常；Degraded 相邻档重叠；Empty 总宽或档数为零；Failed 入参非法。 */
sealed interface ReachStage {

    data object Ready : ReachStage

    data object Degraded : ReachStage

    data object Empty : ReachStage

    data object Failed : ReachStage
}
