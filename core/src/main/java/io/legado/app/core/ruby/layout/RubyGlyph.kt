package io.legado.app.core.ruby.layout

/**
 * 注音夹批 · 叠排模型（不可变纯数据，纯 JVM 零平台依赖）。
 *
 * 职责边界：本件只描述「一字 + 其上注音」的几何与状态；宽度折算归 [RubyWidths]，
 * 逐字排布归 [RubyArrange]，门面编排归 [RubyLayout]。字体度量 / 绘制归接线层另单。
 */

/**
 * 单字注音槽状态（包内自声明枚举，不散字符串）。
 * - [PLAIN]：注音宽在比例阈值内，原形上下叠排。
 * - [COMPRESSED]：注音超宽，已在可读下限内压缩字号 / 字距后叠排。
 * - [WRAPPED]：压缩仍超宽，注音按音节折成上下两段两行叠排，横向不增宽。
 * - [INVALID]：几何非法（宽非正等），不进正式版面。
 */
enum class RubyMark { PLAIN, COMPRESSED, WRAPPED, INVALID }

/**
 * 一字及其注音的几何输入。
 * @param char 原字（原值回传，便于接线层核对）。
 * @param glyphWidth 字身宽（度量单位由上层字体档注入，本件不绑定像素 / 格）。
 * @param rubyText 注音串（音节间以空格分隔，便于按音节切点换行）。
 * @param rubyWidth 注音串原形宽（与 [glyphWidth] 同一度量单位）。
 * @param syllableCount 音节数；与空格切分数对账，为 0 表示无有效注音。
 */
data class RubyGlyph(
    val char: Char,
    val glyphWidth: Float,
    val rubyText: String,
    val rubyWidth: Float,
    val syllableCount: Int,
)

/**
 * 落定的注音槽：横向偏移与槽宽由排布件计算，保证行内槽与槽不重叠。
 * @param glyph 几何输入原值回传。
 * @param slotWidth 槽宽 = max(字身宽, 落定后注音宽)；上下叠排两向取大者，互不侵占。
 * @param offsetX 本行内横向起始偏移（前序槽宽累加，确定性可复算）。
 * @param mark 槽状态。
 * @param note 成因 / 留痕短句；任何压缩、换行分支都必须写明，禁静默降级。
 */
data class RubySlot(
    val glyph: RubyGlyph,
    val slotWidth: Float,
    val offsetX: Float,
    val mark: RubyMark,
    val note: String,
)

/**
 * 一行注音槽序列及其行宽。
 * @param slots 本行槽序列（顺序与原字一致）。
 * @param lineWidth 本行累加宽（末槽 offsetX + 槽宽）。
 * @param compressedCount 本行触发压缩的槽数（留痕对账用）。
 * @param wrappedCount 本行触发注音两段换行的槽数（留痕对账用）。
 */
data class RubyLine(
    val slots: List<RubySlot>,
    val lineWidth: Float,
    val compressedCount: Int,
    val wrappedCount: Int,
)
