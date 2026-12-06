package io.legado.app.core.statweek.weekletter

/**
 * 文本拼装过程中被截断 / 钳制行的留痕载体。
 *
 * 为什么截断也要留痕：超长行被省略号收短后，原文信息已丢；留存原文与截断后文本，
 * 对账时才能核对「丢了多少、丢的是哪一段」。
 */
data class LetterTrace(
    /** 截断前的原始整句文本，原样留存。 */
    val originalText: String,
    /** 截断后实际落进周报的文本。 */
    val keptText: String,
    /** 判定分支一句话说明，取值见 [WeekLetterComposer] 的 REASON_* 常量。 */
    val reason: String,
)
