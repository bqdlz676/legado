package io.legado.app.core.backup.restore.rollback

import io.legado.app.core.backup.restore.plan.RestoreStep

/**
 * 失败回滚顺序（不可变）。
 *
 * @property rollbackEntities 待回滚实体，按执行逆序排列；跳过步与未执行步已剔除。
 * @property skippedEntities 被跳过、不参与回滚的实体留痕。
 */
data class RollbackPlan(
    val rollbackEntities: List<String>,
    val skippedEntities: List<String>,
) {
    /** 无待回滚实体。 */
    fun isEmpty(): Boolean = rollbackEntities.isEmpty()

    companion object {
        /**
         * 据已执行步骤排回滚序列：执行序列逆序回滚；跳过步与未在 executed 内的步不回滚。
         *
         * @param steps 计划步骤（按执行序）。
         * @param executed 实际已落地实体名集合；不在其中的步视为未执行。
         */
        fun from(steps: List<RestoreStep>, executed: Set<String>): RollbackPlan {
            val rollback = steps.asReversed().filter { step ->
                !step.isSkipped() && step.entity in executed
            }.map { it.entity }
            val skipped = steps.filter { it.isSkipped() }.map { it.entity }
            return RollbackPlan(rollbackEntities = rollback, skippedEntities = skipped)
        }
    }
}
