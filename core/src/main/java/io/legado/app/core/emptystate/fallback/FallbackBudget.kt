package io.legado.app.core.emptystate.fallback

/**
 * 兜底动作预算：限制同屏动作数上限，并对重复出现的动作做抑制，避免同一兜底键反复弹出。
 * 纯数值规则，不碰时间 / 随机 / IO；历史列表由上层按调用顺序喂回，本类只判 admit / trim。
 *
 * @param maxActions 同屏动作数上限，必须 ≥1；非法值经 [normalized] 夹到 1。
 * @param repeatAllowance 同一动作在历史中允许出现的次数，超过即抑制；必须 ≥0。
 */
data class FallbackBudget(
    val maxActions: Int = DEFAULT_MAX_ACTIONS,
    val repeatAllowance: Int = DEFAULT_REPEAT_ALLOWANCE,
) {

    /** 非法值回落：上限不为负、重复额度不为负，返回修正副本，不抛异常。 */
    fun normalized(): FallbackBudget = copy(
        maxActions = maxActions.coerceAtLeast(1),
        repeatAllowance = repeatAllowance.coerceAtLeast(0),
    )

    /** 给定候选动作数量是否在同屏预算内；0 个动作不计入预算（由计划非空不变量另行约束）。 */
    fun withinBudget(actionCount: Int): Boolean = actionCount in 1..normalized().maxActions

    /**
     * 动作是否允许再次出现：历史中同一动作出现次数未超 [repeatAllowance] 即放行。
     * 历史只计数、不查时间窗，避免依赖系统钟。
     */
    fun admits(action: FallbackAction, history: List<FallbackAction>): Boolean =
        history.count { it == action } <= normalized().repeatAllowance

    /**
     * 整理动作组：先按出现顺序去重，再截断到上限。去重保留首次出现位置，截断取前 N 项。
     */
    fun trim(actions: List<FallbackAction>): List<FallbackAction> {
        val dedup = actions.distinct()
        val cap = normalized().maxActions
        return if (dedup.size > cap) dedup.take(cap) else dedup
    }

    companion object {
        /** 同屏默认最多露出三个动作键。 */
        const val DEFAULT_MAX_ACTIONS: Int = 3

        /** 同一动作默认允许出现一次，第二次起抑制。 */
        const val DEFAULT_REPEAT_ALLOWANCE: Int = 1
    }
}
