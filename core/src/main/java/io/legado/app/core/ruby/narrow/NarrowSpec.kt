package io.legado.app.core.ruby.narrow

/**
 * 注音夹批 · 窄行回退规格模型（不可变纯数据，纯 JVM 零平台依赖）。
 *
 * 职责边界：本件只定义降级档位、规格输入与度量字形；宽宽归 [NarrowMeasure]，
 * 降级决策归 [NarrowDowngrade]，门面编排归 [NarrowFallback]。
 */

/**
 * 注音呈现档位（包内自声明枚举，不散字符串）。
 * - [RUBY_ABOVE]：字上注音（注音叠在字身上方，占双宽槽）。
 * - [INLINE_NOTE]：行末夹批（注音退为行末附注串，不占字上槽宽）。
 */
enum class RubyMode { RUBY_ABOVE, INLINE_NOTE }

/**
 * 窄行回退规格。
 * @param lineWidth 可用行宽（与字形宽同一度量单位）。
 * @param rubyReserveRatio 字上注音的安全边距比例（0 ~ 0.5）：需求宽须 ≤ 行宽 ×(1 - 边距)
 *   才留字上注音；留出余量避免注音贴边。
 * @param nowMs 上层注入的时间戳（毫秒）；本件不读系统钟。
 */
data class NarrowSpec(
    val lineWidth: Float,
    val rubyReserveRatio: Float,
    val nowMs: Long,
)

/**
 * 窄行度量用字形（与 layout 包叠排槽模型解耦，跨包不共享可变符号）。
 * @param char 原字。
 * @param glyphWidth 字身宽。
 * @param rubyText 注音串（可空串：该字无有效注音，夹批回落原字）。
 * @param rubyWidth 注音原形宽。
 */
data class NarrowGlyph(
    val char: Char,
    val glyphWidth: Float,
    val rubyText: String,
    val rubyWidth: Float,
)
