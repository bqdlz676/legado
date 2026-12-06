package io.legado.app.a.state

/**
 * 一次迁移的裁决结果。
 *
 * @param state 裁决后的阶段：合法迁移为新态，非法迁移保持原态
 * @param accepted 是否放行；非法迁移对应 rejected，全程不抛异常
 */
data class TransitionResult(
    val state: LoadStage,
    val accepted: Boolean,
) {
    /** 与 accepted 互补：非法迁移为 true，供观测侧计数。 */
    val rejected: Boolean get() = !accepted
}

/**
 * 五态迁移裁决器（纯函数，无副作用、无平台依赖）。
 *
 * 裁决口径：
 * - 目标在源态邻接表内即放行；
 * - Error → Ready 是特例：必须带显式 [retry] 标记，无 retry 一律驳回；
 * - 非法迁移不抛异常，返回原态 + rejected。
 */
object Machine {

    /**
     * 裁决从 [from] 迁到 [to] 是否合法。
     *
     * @param retry 显式重试标记；仅 Error→Ready 消费此标记
     */
    fun transition(from: LoadStage, to: LoadStage, retry: Boolean = false): TransitionResult {
        if (from == to) return TransitionResult(from, accepted = false)
        if (!from.canReach(to)) return TransitionResult(from, accepted = false)
        if (from == LoadStage.Error && to == LoadStage.Ready && !retry) {
            return TransitionResult(from, accepted = false)
        }
        return TransitionResult(to, accepted = true)
    }
}
