package io.legado.app.core.host.layoutbreak

/** 断行点计算模型：纯 JVM 纯数据，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/**
 * 一个落位行：[start] 起下标（含）；[end] 止下标（不含）；[width] 本行累计字宽（整数）。
 */
data class BreakSegment(
    val start: Int,
    val end: Int,
    val width: Int,
)

/**
 * 断行快照：[segments] 行序列；[segmentCount] 行数；[breakCount] 断点数（行数减一）；
 * [maxWidth] 每行最大字宽；[oversize] 出现过单字超宽被迫断行；[configured] 阈值已定义。
 */
data class BreakState(
    val segments: List<BreakSegment>,
    val segmentCount: Int,
    val breakCount: Int,
    val maxWidth: Int,
    val oversize: Boolean,
    val configured: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [LayoutbreakHost]。 */
sealed interface BreakEvent {
    /** 定义每行最大字宽 [maxWidth]；非正落 Failed。 */
    data class Define(val maxWidth: Int, val nowMs: Long) : BreakEvent

    /** 对 [text] 按逐字宽 [widths] 计算断点；widths 长度须与 text 一致。nowMs 仅作入参。 */
    data class Plan(val text: String, val widths: List<Int>, val nowMs: Long) : BreakEvent

    /** 收口断行：无行时保持 Empty。 */
    data class Close(val nowMs: Long) : BreakEvent

    /** 复位：清空行序列（统计计数不清零）。 */
    data object Reset : BreakEvent
}

/** 本包内收口标记：PLAIN 常规；HEAD 行首禁标点调整；TAIL 行尾禁开括号调整；OVERSIZE 单字超宽；EMPTY 尚无行；INVALID 参数非法；OFF 阈值未定义。 */
enum class BreakMark {
    PLAIN,
    HEAD,
    TAIL,
    OVERSIZE,
    EMPTY,
    INVALID,
    OFF,
}

/** 宿主显式四态：Ready 常规；Degraded 出现单字超宽；Empty 阈值未定义或尚无行；Failed 参数非法。 */
sealed interface BreakStage {

    data object Ready : BreakStage

    data object Degraded : BreakStage

    data object Empty : BreakStage

    data object Failed : BreakStage
}
