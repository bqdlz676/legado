package io.legado.app.core.source.rulecheck.field

/**
 * 校验报告：issues 为空即通过；valid 为只读口径，供上层直接取用。
 * @param issues 按「规则自洁 → 必填 → 类型 → 互斥」顺序累积的明细
 */
data class FieldReport(
    val issues: List<FieldIssue>,
) {
    val valid: Boolean get() = issues.isEmpty()
}

/**
 * 规则字段校验器（纯 JVM 纯函数）。
 *
 * 校验全程不抛异常：脏数据全部落为 [FieldIssue] 明细，由上层决定是否阻断。
 * 〔纯函数承诺〕不修改入参 Map/List，不读时钟、不打日志、不调随机数。
 */
object FieldValidator {

    /**
     * 按规则表校验值表。
     *
     * 顺序口径：规则自洁（空键）→ 必填 → 类型 → 互斥，分段排列便于上层按段定位。
     * @param rules 字段规则表
     * @param values 字段值表；键存在但值为空白，必填口径下按缺失处理
     */
    fun validate(rules: List<FieldRule>, values: Map<String, String>): FieldReport {
        val issues = mutableListOf<FieldIssue>()

        // 1. 规则自洁：空键规则先报脏并剔除，避免脏键污染后续互斥组统计。
        val cleanRules = rules.filter { rule ->
            if (rule.key.isBlank()) {
                issues.add(FieldIssue(FieldReason.EMPTY_KEY, rule.key, "规则键名为空"))
                false
            } else {
                true
            }
        }

        // 2. 必填 + 类型：缺失与类型不符分列，方便上层区分「没填」与「填错」。
        val present = mutableSetOf<String>()
        for (rule in cleanRules) {
            val raw = values[rule.key]
            if (raw == null || raw.isBlank()) {
                if (rule.required) {
                    issues.add(FieldIssue(FieldReason.REQUIRED_MISSING, rule.key, "必填字段缺失"))
                }
                continue
            }
            present.add(rule.key)
            if (!rule.type.matches(raw)) {
                issues.add(
                    FieldIssue(FieldReason.TYPE_MISMATCH, rule.key, "值「$raw」不符合类型 ${rule.type}"),
                )
            }
        }

        // 3. 互斥：同组命中 ≥2 即冲突；明细列出组内全部命中键，便于上层提示二选一。
        cleanRules.filter { it.mutexGroup != null }
            .groupBy { it.mutexGroup!! }
            .forEach { (group, groupRules) ->
                val hit = groupRules.map { it.key }.filter { it in present }
                if (hit.size >= 2) {
                    issues.add(
                        FieldIssue(
                            FieldReason.MUTEX_CONFLICT,
                            group,
                            "互斥组「$group」同时命中：${hit.joinToString("、")}",
                        ),
                    )
                }
            }

        return FieldReport(issues.toList())
    }
}
