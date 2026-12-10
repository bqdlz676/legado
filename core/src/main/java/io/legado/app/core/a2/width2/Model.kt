package io.legado.app.core.a2.width2

/**
 * 三态标记（包内自声明，不跨包引用）。
 *
 * - [PLAIN] 正常：全部码点由静态宽表命中，无推定 / 钳制 / 非法情形。
 * - [ASSUMED] 推定：码点落在静态表之外，按窄宽 1 格兜底，留待上层复核。
 * - [CLAMPED] 钳制：累计宽度超出预算，前缀在合法码点边界处截断。
 * - [INVALID] 非法：空串、负预算等无法进入宽度测算的输入。
 */
enum class WidthMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 字宽体例。
 *
 * [NARROW] 窄体 1 格；[WIDE] 东亚宽体 2 格；[EMOJI] 表情 / 区域指示符 2 格；
 * [COMBINING] 组合附加符 0 格；[CONTROL] 控制符 0 格；[UNKNOWN] 表外码点待推定。
 */
enum class WidthKind2 { NARROW, WIDE, EMOJI, COMBINING, CONTROL, UNKNOWN }

/**
 * 单码点宽度回执（只读）。
 *
 * @param codepoint Unicode 码点（UTF-32 数值，非 UTF-16 代码单元）
 * @param kind 字宽体例
 * @param width 计入显示宽度的格数：0 / 1 / 2
 * @param mark 三态标记
 */
data class GlyphWidth2(
    val codepoint: Int,
    val kind: WidthKind2,
    val width: Int,
    val mark: WidthMark2,
)

/**
 * 整串宽度与截断回执（只读）。
 *
 * @param text 原始入串
 * @param prefix 预算内前缀（整串未超预算时等于 [text]）
 * @param totalWidth 整串累计显示宽度
 * @param prefixWidth 前缀累计显示宽度
 * @param codepointCount 码点个数（代理对计 1）
 * @param surrogatePairCount 代理对个数（高代理 + 低代理计 1）
 * @param combiningCount 组合附加符个数
 * @param emojiCount 表情 / 区域指示符个数
 * @param mark 三态标记
 */
data class WidthRun2(
    val text: String,
    val prefix: String,
    val totalWidth: Int,
    val prefixWidth: Int,
    val codepointCount: Int,
    val surrogatePairCount: Int,
    val combiningCount: Int,
    val emojiCount: Int,
    val mark: WidthMark2,
)
