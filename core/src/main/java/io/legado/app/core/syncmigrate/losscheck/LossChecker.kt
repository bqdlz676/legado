package io.legado.app.core.syncmigrate.losscheck

/**
 * 迁移前损失检测：必填缺失 / 类型不符逐条检出，按字段分组计数，不可迁移字段出报告（纯 JVM 纯函数）。
 *
 * 为什么缺键与 null 都算缺失：旧快照迁移时显式 null 与未写键对新侧等价，都拿不到可用值；
 * 分开记没有处置差异，合并为 [LossIssue.MissingRequired]。
 * 为什么不可迁移清单只收硬伤：必填缺失与类型不符会让新侧起不来，必须拦在迁移前；可选项
 * 缺席不阻断迁移，不进不可迁移清单。
 */
object LossChecker {

    /** 分组计数：一组内缺失条数与不符条数分开记。 */
    data class GroupCount(
        val group: String,
        val missing: Int,
        val mismatch: Int,
    ) {
        /** 本组问题总数。 */
        fun total(): Int = missing + mismatch
    }

    /**
     * 检测回执：问题清单 + 分组计数 + 不可迁移字段名清单；不改入参快照。
     *
     * @param issues 逐条问题，顺序按规格声明序。
     * @param byGroup 分组计数，出现顺序按规格中分组首次出现序。
     * @param nonMigratable 存在硬伤、阻断本次迁移的字段名清单。
     */
    data class LossReport(
        val issues: List<LossIssue>,
        val byGroup: List<GroupCount>,
        val nonMigratable: List<String>,
    ) {
        /** 问题总条数。 */
        fun issueCount(): Int = issues.size

        /** 是否存在阻断迁移的硬伤。 */
        fun blocksMigration(): Boolean = nonMigratable.isNotEmpty()
    }

    /**
     * 按规格检测快照。
     *
     * @param specs 字段规格清单。
     * @param snapshot 待迁快照键值表。
     */
    fun check(specs: List<FieldSpec>, snapshot: Map<String, Any?>): LossReport {
        val issues = mutableListOf<LossIssue>()
        val missingByGroup = mutableMapOf<String, Int>()
        val mismatchByGroup = mutableMapOf<String, Int>()
        val nonMigratable = mutableListOf<String>()

        specs.forEach { spec ->
            val present = snapshot.containsKey(spec.field) && snapshot[spec.field] != null
            when {
                !present && spec.required -> {
                    issues.add(LossIssue.MissingRequired(spec.field, spec.group))
                    missingByGroup[spec.group] = (missingByGroup[spec.group] ?: 0) + 1
                    nonMigratable.add(spec.field)
                }
                present && !spec.kind.matches(snapshot[spec.field]) -> {
                    val actual = FieldKind.Any.actualName(snapshot[spec.field])
                    issues.add(LossIssue.TypeMismatch(spec.field, spec.group, spec.kind, actual))
                    mismatchByGroup[spec.group] = (mismatchByGroup[spec.group] ?: 0) + 1
                    nonMigratable.add(spec.field)
                }
                else -> Unit
            }
        }

        // 分组按首次出现序汇总；组名集合来自规格遍历顺序，保证回执顺序稳定可断言。
        val groupOrder = specs.map { it.group }.distinct()
        val byGroup = groupOrder.map { group ->
            GroupCount(
                group = group,
                missing = missingByGroup[group] ?: 0,
                mismatch = mismatchByGroup[group] ?: 0,
            )
        }

        return LossReport(
            issues = issues.toList(),
            byGroup = byGroup,
            nonMigratable = nonMigratable.toList(),
        )
    }
}
