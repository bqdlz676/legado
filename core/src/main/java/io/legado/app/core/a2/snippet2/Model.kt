package io.legado.app.core.a2.snippet2

/**
 * 命中片段窗口与高亮区间内核 · 数据模型（辅助件）。
 *
 * 纯函数纯数据：不持线程、不做 IO、不读文件；三态与车道全部用枚举，不散字符串。
 * 区间一律半开半闭 [start, end)。本包与 snippet2 之外的任何 a2 包互不 import。
 */

/** 三态标记：assumed / clamped / invalid，另设 [PLAIN] 为正常态。 */
enum class Mark2 {
    /** 正常区间，无推定 / 钳制 / 非法情形。 */
    PLAIN,

    /** 窗口由相邻命中兜底推定，非精确边界。 */
    ASSUMED,

    /** 区间越界被钳回文本边界，或窗口数超上限被截断。 */
    CLAMPED,

    /** 输入非法（长度非正、区间反转等），结果不可用于高亮。 */
    INVALID,
}

/**
 * 高亮命中区间（不可变），半开半闭 [start, end)。
 *
 * @param start 起始下标（含）。
 * @param end 结束下标（不含）。
 * @param mark 三态标记。
 */
data class HitRange(
    val start: Int,
    val end: Int,
    val mark: Mark2,
)

/**
 * 一个片段窗口（不可变）。
 *
 * @param origin 生成该窗口的命中下标。
 * @param start 窗口起始下标（含）。
 * @param end 窗口结束下标（不含）。
 * @param ranges 落在该窗口内的高亮区间。
 */
data class SnippetWindow(
    val origin: Int,
    val start: Int,
    val end: Int,
    val ranges: List<HitRange>,
)

/**
 * 一轮切片的只读回执。
 *
 * @param windows 分组后的片段窗口列表。
 * @param dropped 超出窗口上限被丢弃的分组数。
 * @param invalid 本轮输入是否非法；非法时 [windows] 为空。
 */
data class SnippetResult(
    val windows: List<SnippetWindow>,
    val dropped: Int,
    val invalid: Boolean,
)
