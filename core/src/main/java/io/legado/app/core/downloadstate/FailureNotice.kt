package io.legado.app.core.downloadstate

/**
 * 失败三要素通知（DL-STATE-01 / FEED-ERROR-01 / FEED-STATE-01）。
 *
 * 为什么三要素不可缺：任何失败只给一句「失败了」都不可行动；调用方必须同时看到
 * ①原因 ②下一步动作 ③替代方案。三要素在构造期做非空断言，空串 / 纯空白直接拒收，
 * 不允许把残缺文案塞进状态层。
 *
 * @param reason 失败原因（可读短句，如「当前网络不可用」）
 * @param nextAction 下一步动作（如「检查网络后点击重新下载」）
 * @param alternative 替代方案（如「先读已下载章节，或改用仅 WiFi 下载」）
 */
data class FailureNotice(
    val reason: String,
    val nextAction: String,
    val alternative: String,
) {
    init {
        require(reason.isNotBlank()) { "FailureNotice.reason 不可为空" }
        require(nextAction.isNotBlank()) { "FailureNotice.nextAction 不可为空" }
        require(alternative.isNotBlank()) { "FailureNotice.alternative 不可为空" }
    }

    /** 拼展示文案：三要素依次成文；构造期已保证无缺项。 */
    fun message(): String = "$reason；$nextAction；$alternative"

    companion object {
        /**
         * 状态未知 / 配置缺失等 kill-switch 兜底文案。
         *
         * 为什么三要素由本件固定补齐：未知态也不允许空白屏；兜底词必须自带可行动动作与
         * 退路，文案集中在此处维护，不在各分支里临时拼字符串。
         */
        fun unknown(): FailureNotice = FailureNotice(
            reason = "当前状态无法识别",
            nextAction = "稍后重试当前操作",
            alternative = "先使用已下载内容，或在设置中检查对应开关",
        )
    }
}
