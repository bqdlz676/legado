package io.legado.app.core.datamigrate

/**
 * 失败三要素（FEED-ERROR-01 口径）：原因 + 下一步动作 + 替代方案。
 *
 * @param reason 失败原因，具体到校验 / 中断 / 存储等环节。
 * @param action 下一步可执行动作，如检查存储后点击继续。
 * @param alternative 替代方案，如先阅读本机存量内容。
 */
data class FailureInfo(
    val reason: String,
    val action: String,
    val alternative: String,
)
