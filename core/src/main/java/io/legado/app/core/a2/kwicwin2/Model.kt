package io.legado.app.core.a2.kwicwin2

/**
 * 三态标记（包内自声明，不跨包引用）：与既有 a2 各包口径一致。
 *
 * - [PLAIN] 窗口完整落在文本内部，无推定、钳制、非法情形。
 * - [ASSUMED] 兜底推定态：命中落在词间空白缝里，中心词按最近邻词回退落位。
 * - [CLAMPED] 越界钳制态：左右取词数为负被钳为 0，或可扩展语词被文本边界截断。
 * - [INVALID] 非法输入态：空文本、命中起点为负、终点超长、起点晚于终点、整串空白无词。
 */
enum class MarkW2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 词元（不可变）：一段连续非空白字符在原文中的半开区间 [start, end)。
 *
 * @param index 词元在词表中的序号（从 0 起）
 * @param text 词元原文
 * @param start 起点下标（含）
 * @param end 终点下标（不含）
 */
data class WinToken2(
    val index: Int,
    val text: String,
    val start: Int,
    val end: Int,
)

/**
 * 词级上下文窗回执（不可变）：中心词 + 左侧语词 + 右侧语词 + 字符区间留痕。
 *
 * @param center 中心词序号；非法回执为 -1
 * @param centerToken 中心词元原文；非法回执为 null
 * @param left 中心词左侧语词（按原文次序）
 * @param right 中心词右侧语词（按原文次序）
 * @param start 窗口字符半开起点
 * @param end 窗口字符半开终点
 * @param hitStart 入参命中起点（含）
 * @param hitEnd 入参命中终点（不含）
 * @param mark 三态标记
 */
data class WinWindow2(
    val center: Int,
    val centerToken: WinToken2?,
    val left: List<WinToken2>,
    val right: List<WinToken2>,
    val start: Int,
    val end: Int,
    val hitStart: Int,
    val hitEnd: Int,
    val mark: MarkW2,
) {
    /** 窗口覆盖的词元总数（中心 + 左 + 右）。 */
    val tokenCount: Int get() = left.size + right.size + if (centerToken != null) 1 else 0
}
