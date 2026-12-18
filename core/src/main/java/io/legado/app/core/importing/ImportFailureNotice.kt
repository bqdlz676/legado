package io.legado.app.core.importing

/**
 * 可行动失败提示：原因 + 下一步动作 + 替代方案三要素，缺一不可。
 *
 * 同 FEED-STATE-01 口径：失败文案不许只丢一句「导入失败」，必须让用户知道
 * 发生了什么、现在能做什么、还有什么退路；三要素任一空白即视为提示不可用，
 * 上层不得据此白屏渲染。
 *
 * @param code 失败原因编码，供分支接线。
 * @param reason 发生了什么（不允许空白）。
 * @param nextAction 下一步动作（不允许空白）。
 * @param alternative 替代方案（不允许空白）。
 */
data class ImportFailureNotice(
    val code: FailureCode,
    val reason: String,
    val nextAction: String,
    val alternative: String,
) {
    /** 三要素非空自检：任一段空白即视为提示不可用。 */
    fun isActionable(): Boolean =
        reason.isNotBlank() && nextAction.isNotBlank() && alternative.isNotBlank()
}
