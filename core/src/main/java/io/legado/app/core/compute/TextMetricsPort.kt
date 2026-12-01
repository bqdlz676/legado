package io.legado.app.core.compute

/**
 * 文本度量端口（可注入接缝，纯 JVM）。
 *
 * 为什么需要它：分页 / 排版预算必须量字宽、算行高，但 Android 的 `Paint` 属于平台 API，
 * 直接引进 core 会破纯度闸（`data_scripts/check-core-purity.py:31` 的 `android.*` 前缀判红）。
 * 本端口把度量抽象出去：生产实现接平台 `Paint` 度量结果，测试缝 Fake 按固定字宽 / 行高钉住断言。
 *
 * 谁消费：[PaginationBudget] 的容量估算与逐字折行；不消费任何视觉类型，KDoc 只描述 px 数值。
 *
 * 边界口径：实现方必须对空串返回 0、对非正字号 / 行距返回 0（不抛异常）；参数合法性校验
 * 归调用方（预算侧兜底为 0 容量），端口自身不做 clamp。
 */
interface TextMetricsPort {

    /**
     * 测量一段文本在给定字号（px）下的单行宽度（px）。
     *
     * @param text 待量文本；空串返回 0。
     * @param fontSizePx 字号（px）；非正值返回 0。
     */
    fun measureWidth(text: CharSequence, fontSizePx: Float): Float

    /**
     * 单行行高（px，已含行距系数，调用方不再叠加行距）。
     *
     * @param fontSizePx 字号（px）；非正值返回 0。
     * @param lineSpacingRatio 行距系数（1.0 = 单倍行高）；非正值返回 0。
     */
    fun lineHeightPx(fontSizePx: Float, lineSpacingRatio: Float): Float
}
