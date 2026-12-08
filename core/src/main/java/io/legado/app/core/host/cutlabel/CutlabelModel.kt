package io.legado.app.core.host.cutlabel

/**
 * 标签容字包：档宽与字高推算标签可容字数、是否截断与建议字号，纯 JVM 纯整数，本包独立声明。
 */

/**
 * 标签装配结果（全部整数，禁 null）。
 *
 * @property capacity 一行可容字数 = 档宽 / 字高（除零先判）。
 * @property requested 标签请求字数。
 * @property truncated 请求字数超过容量。
 * @property suggestedFontHeight 容下请求字数的建议字高，取档宽 / 请求字数，下限 MIN_FONT。
 */
data class LabelSlot(
    val tierWidth: Int,
    val fontHeight: Int,
    val capacity: Int,
    val requested: Int,
    val truncated: Boolean,
    val suggestedFontHeight: Int,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [CutlabelHost]。 */
sealed interface LabelEvent {

    /** 按档宽、字高与请求字数估容；非法入参落 Failed，档宽或字高为 0 落 Empty。 */
    data class Fit(
        val tierWidth: Int,
        val fontHeight: Int,
        val requested: Int,
        val nowMs: Long,
    ) : LabelEvent

    /** 复位：清空标签结果（累计统计不清零）。 */
    data object Reset : LabelEvent
}

/** 收口标记：READY 容得下；TRUNCATED 被截断；WIDTH_ZERO 档宽为零；HEIGHT_ZERO 字高为零；INVALID 入参非法。 */
enum class LabelMark {
    READY,
    TRUNCATED,
    WIDTH_ZERO,
    HEIGHT_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 容字正常；Degraded 标签截断；Empty 档宽或字高为零；Failed 入参非法。 */
sealed interface LabelStage {

    data object Ready : LabelStage

    data object Degraded : LabelStage

    data object Empty : LabelStage

    data object Failed : LabelStage
}
