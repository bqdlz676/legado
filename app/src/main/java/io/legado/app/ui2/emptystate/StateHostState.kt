package io.legado.app.ui2.emptystate

import io.legado.app.core.emptystate.EmptyState
import io.legado.app.core.emptystate.StateClassifier
import io.legado.app.core.emptystate.StateSignals
import io.legado.app.core.emptystate.fallback.FallbackAction
import io.legado.app.core.emptystate.fallback.FallbackPlan
import io.legado.app.core.emptystate.fallback.FallbackPlanner
import io.legado.app.core.emptystate.text.StateCopy
import io.legado.app.core.emptystate.text.StateCopyBuilder

/**
 * 页面挂在容器上的单一宿主态：收口「当前态 + 兜底计划 + 落地文案」三件套。
 *
 * 纯 Kotlin 数据与派生判断，不持有 Compose 实例化上下文，可在本地单测逐分支校验；
 * 容器只按 [showsContent] / [primaryAction] 分发，不再各自拼态判定。
 *
 * @param state 经分类器归出的边界态。
 * @param fallbackPlan 兜底计划；就绪态为 null，容器不挂动作键。
 * @param copy 落地文案，由文案装配器按态产出。
 */
data class StateHostState(
    val state: EmptyState,
    val fallbackPlan: FallbackPlan?,
    val copy: StateCopy,
) {

    /** 就绪态直出内容；其余八态走兜底块。 */
    val showsContent: Boolean get() = state == EmptyState.Ready

    /** 是否渲染兜底块：与 [showsContent] 互斥。 */
    val showsBlock: Boolean get() = !showsContent

    /** 首选兜底动作；无计划时返回 null，容器不触发兜底回调。 */
    val primaryAction: FallbackAction? get() = fallbackPlan?.primary

    companion object {

        /**
         * 从信号一路收口：分类判态 → 规划兜底 → 装配文案。
         * 就绪态不挂兜底计划；其余态计划必非空（规划器不变量保证）。
         */
        fun resolve(signals: StateSignals): StateHostState {
            val state = StateClassifier.classify(signals)
            val plan = FallbackPlanner.plan(state, signals)
            val copy = StateCopyBuilder().state(state).build()
            return StateHostState(
                state = state,
                fallbackPlan = if (state == EmptyState.Ready) null else plan,
                copy = copy,
            )
        }
    }
}
