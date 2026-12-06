package io.legado.app.core.backup.restore.plan

/**
 * 计划非法情形原因码。
 */
enum class PlanIssue {
    /** 空计划：入表无任何步骤。 */
    EMPTY_PLAN,

    /** 重复步骤：同一实体名出现多次，保留首条。 */
    DUPLICATE_STEP,

    /** 未知实体：实体名不在已知集合，或依赖指向未知实体。 */
    UNKNOWN_ENTITY,

    /** 步骤自相矛盾：实体名空白，或依赖表把自己列进去（[RestoreStep.isValid] 为假）。 */
    MALFORMED_STEP,
}

/**
 * 单条兜底记录：被拒步骤 + 原因码 + 人读明细。
 *
 * @property step 被拒步骤；null 仅用于整表为空这类无步骤可挂的情形。
 * @property reason 原因码，见 [PlanIssue]。
 * @property detail 明细短句，恒非空。
 */
data class PlanIssueNote(
    val step: RestoreStep?,
    val reason: PlanIssue,
    val detail: String,
)

/**
 * 守卫裁决结果（不可变）。
 *
 * @property accepted 通过守卫的步骤，可进入计划编排。
 * @property rejected 被兜底剔除的步骤。
 * @property notes 全部留痕记录（含空计划一条）。
 * @property reasonCodes 出现过的原因码集合，供上层按码分流。
 */
data class GuardResult(
    val accepted: List<RestoreStep>,
    val rejected: List<RestoreStep>,
    val notes: List<PlanIssueNote>,
    val reasonCodes: Set<PlanIssue>,
) {
    /** 是否出现过任一非法情形。 */
    fun hasIssue(): Boolean = reasonCodes.isNotEmpty()
}

/**
 * 计划兜底守卫：空计划、重复步骤、未知实体三类非法情形一律不抛错，剔非法项、留原因码。
 */
object PlanGuard {

    /**
     * 校验步骤表。
     *
     * @param steps 待入计划步骤；空表落 [PlanIssue.EMPTY_PLAN]，accepted 为空。
     * @param knownEntities 合法实体名集合；步骤实体与其依赖实体均须在内。
     */
    fun check(steps: List<RestoreStep>, knownEntities: Set<String>): GuardResult {
        if (steps.isEmpty()) {
            return GuardResult(
                accepted = emptyList(),
                rejected = emptyList(),
                notes = listOf(
                    PlanIssueNote(null, PlanIssue.EMPTY_PLAN, "计划为空：无任何恢复步骤"),
                ),
                reasonCodes = setOf(PlanIssue.EMPTY_PLAN),
            )
        }

        val accepted = mutableListOf<RestoreStep>()
        val rejected = mutableListOf<RestoreStep>()
        val notes = mutableListOf<PlanIssueNote>()
        val seen = HashSet<String>()

        steps.forEach { step ->
            when {
                // 先判自洽再判是否已知：分支顺序决定原因码，脏数据要报 MALFORMED_STEP 而不是「未知实体」。
                !step.isValid() -> {
                    rejected.add(step)
                    val why = if (step.entity.isBlank()) "实体名为空白" else "依赖表含自身「${step.entity}」"
                    notes.add(PlanIssueNote(step, PlanIssue.MALFORMED_STEP, "步骤不自洽：$why"))
                }
                step.entity !in knownEntities -> {
                    rejected.add(step)
                    notes.add(
                        PlanIssueNote(step, PlanIssue.UNKNOWN_ENTITY, "实体「${step.entity}」不在已知实体集合"),
                    )
                }
                step.dependsOn.any { it !in knownEntities } -> {
                    rejected.add(step)
                    val missing = step.dependsOn.filter { it !in knownEntities }.joinToString(",")
                    notes.add(
                        PlanIssueNote(step, PlanIssue.UNKNOWN_ENTITY, "依赖实体「$missing」未知"),
                    )
                }
                step.entity in seen -> {
                    rejected.add(step)
                    notes.add(
                        PlanIssueNote(step, PlanIssue.DUPLICATE_STEP, "实体「${step.entity}」重复登记，保留首条"),
                    )
                }
                else -> {
                    accepted.add(step)
                    seen.add(step.entity)
                }
            }
        }

        return GuardResult(
            accepted = accepted,
            rejected = rejected,
            notes = notes,
            reasonCodes = notes.map { it.reason }.toSet(),
        )
    }
}
