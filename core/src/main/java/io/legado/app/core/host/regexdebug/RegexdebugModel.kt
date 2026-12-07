package io.legado.app.core.host.regexdebug

/**
 * 命中上下文映射层模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立
 * 声明自己的区间、窗口与映射结果，不引用其他 host 包）。
 */

/**
 * 命中在样本文本中的半开区间 `[start, end)`；区间口径恒为样本下标。
 *
 * @property start 起始下标，含。
 * @property end 结束下标，不含。
 */
data class DebugSpan(
    val start: Int,
    val end: Int,
)

/**
 * 一次命中的上下文窗口：前窗文本、命中文本、后窗文本及两侧实际取到的长度。
 *
 * @property prefix 命中前最多 [RegexdebugHost.WINDOW] 个字符。
 * @property match 命中原文。
 * @property suffix 命中后最多 [RegexdebugHost.WINDOW] 个字符。
 * @property prefixLen 前窗实际字符数；不足窗口即被边界截断。
 * @property suffixLen 后窗实际字符数；不足窗口即被边界截断。
 */
data class DebugWindow(
    val prefix: String,
    val match: String,
    val suffix: String,
    val prefixLen: Int,
    val suffixLen: Int,
)

/**
 * 一次上下文映射的只读结果：样本、原区间、窗口与高亮下标（相对窗口起点）。
 *
 * @property sample 被映射的样本文本。
 * @property span 命中原区间；非法输入时为 `(0, 0)`。
 * @property window 前后窗与命中文本。
 * @property highlightStart 高亮在窗口内的起始下标，含。
 * @property highlightEnd 高亮在窗口内的结束下标，不含。
 * @property mark 映射判定标记。
 * @property nowMs 回执时刻入参；本包不读系统钟，只原样留痕。
 */
data class DebugResult(
    val sample: String,
    val span: DebugSpan,
    val window: DebugWindow,
    val highlightStart: Int,
    val highlightEnd: Int,
    val mark: DebugMark,
    val nowMs: Long,
)

/** 映射判定标记：OK 两侧窗口完整；CLIPPED 任一侧被文本边界截断；INVALID 区间非法；EMPTY 样本为空。 */
enum class DebugMark {

    OK,
    CLIPPED,
    INVALID,
    EMPTY,
}

/**
 * 上下文映射状态机输入事件封闭集合。
 *
 * 视觉层只把「样本 + 命中区间」翻译成这些事件；窗口截取与高亮下标口径
 * 全部收口在 [RegexdebugHost]，渲染层不得自行截上下文。
 */
sealed interface DebugEvent {

    /** 为样本 [sample] 中 [start, end) 的命中装配上下文窗口。 */
    data class Inspect(
        val sample: String,
        val start: Int,
        val end: Int,
        val nowMs: Long,
    ) : DebugEvent

    /** 复位：回到无结果初始态；累计统计不清零。 */
    data object Reset : DebugEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class DebugStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
