package io.legado.app.core.host.ruleblank

/**
 * 空态与兜底建议结果。
 *
 * copyKey：空态文案的资源键，由外层 i18n 层按键取文案；
 * suggestedValue：针对该空态给出的整数建议值（默认栏距 / 默认线宽 / 最小版心宽），
 * 正常态下为 0。
 */
data class RuleBlankStats(
    val copyKey: String,
    val suggestedValue: Long
)
