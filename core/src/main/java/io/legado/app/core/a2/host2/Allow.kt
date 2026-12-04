package io.legado.app.core.a2.host2

/**
 * 域名白名单决策分支（纯 JVM 内核，零平台依赖）。
 * 为什么只留两态：白名单是放行闸，三态以上的「待裁定」会把决策推给上层；
 * 规则本身非法在装配期跳过计数，不进单次主机决策。
 */
enum class AllowOutcome { ALLOWED, DENIED }

private enum class RuleKind { EXACT, SUFFIX }

private data class Rule(val kind: RuleKind, val host: String)

/**
 * 域名白名单：精确匹配 + 后缀通配两型。
 *
 * 通配只允许前缀 `*.example.com`：中缀通配（`a.*.com`）在两段标签之间展开，同一主机
 * 可同时命中多条规则且谁优先不可判定；白名单是放行闸，歧义放行等于把闸常开水。前缀星号
 * 只在标签边界做一次后缀展开，命中集唯一、可逐条对账。
 *
 * 非法规则（空白、星号不在前缀、后缀为空）装配期跳过并计入 [invalidRules]，
 * 不参与任何比对，避免一条脏规则带偏整份名单。
 */
class AllowList(rules: List<String>) {

    private val accepted: List<Rule>
    val invalidRules: Int

    init {
        val kept = mutableListOf<Rule>()
        var bad = 0
        for (raw in rules) {
            val parsed = parseRule(raw)
            if (parsed == null) bad++ else kept.add(parsed)
        }
        accepted = kept
        invalidRules = bad
    }

    private fun parseRule(raw: String): Rule? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("*.")) {
            val suffix = trimmed.substring(2).lowercase()
            if (suffix.isEmpty() || suffix.contains('*') || suffix.contains("..")) return null
            return Rule(RuleKind.SUFFIX, suffix)
        }
        // 星号出现在中缀或后缀：本层不支持，判非法规则而不是退化成精确匹配。
        if (trimmed.contains('*')) return null
        return Rule(RuleKind.EXACT, trimmed.lowercase())
    }

    /**
     * 判定一个主机是否在名单内。空主机直接 DENIED：白名单不替空输入猜来源。
     * 比对前统一小写，主机段大小写不敏感。
     */
    fun check(host: String?): AllowOutcome {
        if (host == null || host.isBlank()) return AllowOutcome.DENIED
        val candidate = host.trim().lowercase()
        for (rule in accepted) {
            val hit = when (rule.kind) {
                RuleKind.EXACT -> candidate == rule.host
                RuleKind.SUFFIX -> candidate == rule.host || candidate.endsWith("." + rule.host)
            }
            if (hit) return AllowOutcome.ALLOWED
        }
        return AllowOutcome.DENIED
    }

    /** 已生效规则条数，供装配端对账「名单收了几条、跳过几条」。 */
    fun ruleCount(): Int = accepted.size
}
