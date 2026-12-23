package io.legado.app.core.host.sealink

/** 纸色与朱色叠加包：纯 JVM 纯整数 ARGB 色彩参数，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/**
 * 叠色输入。
 *
 * @property paper 纸色 ARGB 整数；alpha 为 0 视为非法。
 * @property seal 朱色 ARGB 整数；alpha 为 0 视为非法。
 * @property cover 朱墨覆率 0–1000；越界夹紧并记 Degraded。
 */
data class InkInput(
    val paper: Int,
    val seal: Int,
    val cover: Int,
)

/**
 * 叠色结果（全部整数，禁 null）。
 *
 * @property blended 叠加后色值（ARGB Int）。
 * @property paperLuma 纸色亮度 0–255（整数加权）。
 * @property sealLuma 朱色亮度 0–255（整数加权）。
 * @property contrast 两色亮度差（非负整数）。
 * @property dark 叠加后是否偏暗需压暗判定。
 * @property brightenNeeded 叠加后是否偏暗需提亮。
 */
data class InkResult(
    val blended: Int,
    val paperLuma: Int,
    val sealLuma: Int,
    val contrast: Int,
    val dark: Boolean,
    val brightenNeeded: Boolean,
)

/** 事件封闭集合：叠色、复位；时间由事件携带，Host 不取系统时钟。 */
sealed interface InkEvent {

    /** 给定纸色、朱色与覆率做一次叠加；nowMs 为调用方传入的时间锚。 */
    data class Mix(val paper: Int, val seal: Int, val cover: Int, val nowMs: Long) : InkEvent

    /** 复位：清空叠加结果（累计统计不清零）。 */
    data object Reset : InkEvent
}

/** 处置标记：PLAIN 常规；CLAMPED 覆率越界夹紧；INVALID 色值非法；DARK 偏暗；BRIGHTEN 需提亮；REJECTED Failed 态挡回。 */
enum class InkMark {
    PLAIN,
    CLAMPED,
    INVALID,
    DARK,
    BRIGHTEN,
    REJECTED,
}

/** 宿主显式四态：Ready 常规叠加；Degraded 发生过夹紧；Empty 尚未叠色；Failed 色值非法。 */
sealed interface InkStage {

    data object Ready : InkStage

    data object Degraded : InkStage

    data object Empty : InkStage

    data object Failed : InkStage
}
