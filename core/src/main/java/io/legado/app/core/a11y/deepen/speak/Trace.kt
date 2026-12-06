package io.legado.app.core.a11y.deepen.speak

/**
 * 拼装留痕载体：缺项跳过了哪些段位、补了几个气口、截断命中哪一句，均须可回查。
 *
 * 为什么逐项留痕：对账时要能回答「这段为什么没念」「气口从哪来」「尾巴舍在哪句」；
 * 时刻由入参 `nowMs` 带入，本层不读系统钟。
 */
data class Trace(
    /** 被跳过的段位（空白 / 缺项），按 TITLE、BODY、STATUS 原序记录。 */
    val skippedSections: List<SpeakSection>,
    /** 标点间补入的气口总数。 */
    val breathInserted: Int,
    /** 截断命中的句序号（0 起）；未截断记 -1。 */
    val truncatedAtSentence: Int,
    /** 本次拼装时刻（毫秒，入参化）。 */
    val nowMs: Long,
)
