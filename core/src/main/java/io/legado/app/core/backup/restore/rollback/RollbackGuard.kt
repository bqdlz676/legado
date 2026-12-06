package io.legado.app.core.backup.restore.rollback

/**
 * 回滚收尾标记：全回滚完成 / 中途失败保留部分待人工 / 无可回滚步骤。
 */
enum class RollbackMark {
    /** 计划内实体全部回滚成功。 */
    DONE,

    /** 中途再失败：已成功部分保留，失败点及其余标待人工，不抛错。 */
    PARTIAL_PENDING_MANUAL,

    /** 无待回滚实体（全跳过或全未执行）。 */
    NOT_EXECUTED,
}

/**
 * 回滚守卫结果（不可变）。
 *
 * @property rolledBack 已成功回滚实体（保持回滚顺序）。
 * @property pendingManual 中途再失败、保留现场待人工处理的实体。
 * @property mark 收尾标记。
 */
data class RollbackOutcome(
    val rolledBack: List<String>,
    val pendingManual: List<String>,
    val mark: RollbackMark,
) {
    /** 是否全部回滚干净。 */
    fun allCleared(): Boolean = mark == RollbackMark.DONE
}

/**
 * 回滚守卫：只回滚计划内已执行步骤；中途再失败不抛错——先成功的部分保留，失败点及其余标待人工。
 */
object RollbackGuard {

    /**
     * @param plan 待回滚计划；计划外实体（跳过 / 未执行）一律不触达。
     * @param failedEntities 回滚时再次失败的实体名；从首个失败点起，其后实体一并转待人工。
     */
    fun guard(plan: RollbackPlan, failedEntities: Set<String>): RollbackOutcome {
        if (plan.isEmpty()) {
            return RollbackOutcome(emptyList(), emptyList(), RollbackMark.NOT_EXECUTED)
        }
        val rolled = mutableListOf<String>()
        val pending = mutableListOf<String>()
        var stopped = false
        plan.rollbackEntities.forEach { entity ->
            when {
                stopped -> pending.add(entity)
                entity in failedEntities -> {
                    stopped = true
                    pending.add(entity)
                }
                else -> rolled.add(entity)
            }
        }
        val mark = if (pending.isEmpty()) RollbackMark.DONE else RollbackMark.PARTIAL_PENDING_MANUAL
        return RollbackOutcome(rolledBack = rolled, pendingManual = pending, mark = mark)
    }
}
