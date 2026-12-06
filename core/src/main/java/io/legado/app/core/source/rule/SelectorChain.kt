package io.legado.app.core.source.rule

/**
 * 规则选择链：一条取数规则拆成多步表达式，按顺序串联（纯表达，不执行链式取值）。
 *
 * 〔分工边界〕本件只做 `>>` 切分、逐步 [parseExpr] 归类与人类可读描述；
 * 链式执行（上一步结果喂给下一步）归执行层。空段（首尾 `>>` 或连续 `>>` 夹出的空白）
 * 跳过，不产出空步骤。
 *
 * @param steps 有序步骤；空链表示无规则，健康度统计按 0 步计
 */
data class SelectorChain(val steps: List<RuleExpr>) {

    /**
     * 人类可读描述：步骤按序以 ` → ` 拼接，形如
     * `css(.book) → json(list[0]) → regex(title##1) → literal(章节)`。
     * 只用于日志摘要与调试展示，不参与取值。
     */
    fun describe(): String = steps.joinToString(" → ") { it.describe() }

    private fun RuleExpr.describe(): String = when (this) {
        is RuleExpr.Css -> "css($selector)"
        is RuleExpr.Json -> "json($path)"
        is RuleExpr.Regex ->
            if (group == 0) "regex($pattern)" else "regex($pattern#$group)"
        is RuleExpr.Literal -> "literal($text)"
    }
}

/**
 * 解析规则链原文：按 `>>` 切分多步，逐段去空白、丢弃空段后走 [parseExpr]。
 * 单段语法瑕疵在 [parseExpr] 内降级 [RuleExpr.Literal]，本函数不抛异常。
 */
fun parseChain(raw: String): SelectorChain {
    val steps = raw.split(">>")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { parseExpr(it) }
    return SelectorChain(steps)
}
