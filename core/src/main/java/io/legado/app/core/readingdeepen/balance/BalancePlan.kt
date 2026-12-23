package io.legado.app.core.readingdeepen.balance

/**
 * 行长均衡回执：行槽 + 留痕 + 方差画像 + 顺序守恒标记；不可变。
 *
 * 为什么顺序守恒单独成字段：均衡只挑断点不换字，但回执仍显式带 `orderPreserved`
 * 供上层核对，避免出问题时翻各行拼接再反推。
 */
data class BalancePlan(
    val slots: List<LineSlot>,
    val traces: List<BalanceTrace>,
    val variance: Double,
    val targetLines: Int,
    val fallback: Boolean,
    val orderPreserved: Boolean,
    val invalid: Boolean,
    val recordedAtMs: Long,
) {
    /** 各行文字视图；顺序与原文一致。 */
    val lines: List<String> get() = slots.map { it.text }

    /** 各行拼回的全文；用于核对阅读顺序未变。 */
    val joined: String get() = slots.joinToString("") { it.text }

    /** 总字数；守恒对照用。 */
    val totalChars: Int get() = slots.sumOf { it.text.length }
}
