package io.legado.app.core.backup.restore.plan

/**
 * 整份恢复计划（不可变快照）。
 *
 * @property steps 入计划的全部步骤（已过守卫去重、剔未知）。
 * @property orderedSteps 经 [RestoreOrder] 拓扑排序后的执行序列；同层字典序兜底。
 * @property expectedOverwriteCount 预计覆盖数：OVERWRITE 动作的步数。
 * @property needsClearFirst 是否需先清空本地：存在整项覆盖动作时置真，提示上层先做基底清理。
 */
data class RestorePlan(
    val steps: List<RestoreStep>,
    val orderedSteps: List<RestoreStep>,
    val expectedOverwriteCount: Int,
    val needsClearFirst: Boolean,
) {
    /** 计划步骤总数。 */
    fun stepCount(): Int = steps.size

    /** 字段级合并步数。 */
    fun mergeCount(): Int = steps.count { it.action == RestoreAction.MERGE }

    /** 跳过步数。 */
    fun skipCount(): Int = steps.count { it.isSkipped() }

    /** 是否为空计划。 */
    fun isEmpty(): Boolean = steps.isEmpty()

    companion object {
        /** 空计划：无步骤、无覆盖、不需先清空。 */
        val EMPTY = RestorePlan(emptyList(), emptyList(), 0, false)

        /**
         * 据步骤表编排：顺序走 [RestoreOrder]，覆盖数与清空标志由动作表归组；空表直落 [EMPTY]。
         */
        fun build(steps: List<RestoreStep>): RestorePlan {
            if (steps.isEmpty()) return EMPTY
            val order = RestoreOrder.plan(steps)
            val byEntity = steps.associateBy { it.entity }
            val ordered = order.ordered.mapNotNull { byEntity[it] }
            val overwrite = steps.count { it.action == RestoreAction.OVERWRITE }
            return RestorePlan(
                steps = steps,
                orderedSteps = ordered,
                expectedOverwriteCount = overwrite,
                needsClearFirst = overwrite > 0,
            )
        }
    }
}
