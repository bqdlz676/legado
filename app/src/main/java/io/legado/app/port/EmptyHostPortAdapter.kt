package io.legado.app.port

import io.legado.app.core.port.EmptyHostAction
import io.legado.app.core.port.EmptyHostKind
import io.legado.app.core.port.EmptyHostPort
import io.legado.app.core.port.EmptyHostState

/**
 * [EmptyHostPort] 的 app 侧桥接实现：把空态快照 / 迁移动作接到既有空态视觉件。
 *
 * 〔既有实现命中行·查重留痕〕
 * - `app/src/main/java/io/legado/app/ui/components/InkEmptyState.kt:34`
 *   `fun InkEmptyState(message, modifier, offline, state, compact, actionLabel, onAction)`；
 *   `:40` `actionLabel: String? = null` 动作按钮文案可空；`:44` 文案空白回落「暂无内容」。
 * - `app/src/main/java/io/legado/app/ui/card/EmptyStateCard.kt:81`
 *   `fun EmptyStateCard(kind, onAction, state, modifier)`；`:45`
 *   `enum class EmptyKind { EmptyShelf, NotFound, Offline }` 三变体；`:188`
 *   `private fun EmptyActionButton(` 动作按钮槽。
 *
 * 〔接线口径〕本 Adapter 只做端口快照 ↔ 既有空态件入参的映射；不在回调里装配文案、
 * 不算布局。Compose 绑定点留待调用方改造单按 R3 处理，本件不改既有调用行。
 *
 * 〔未命中显式失败〕既有空态件的外部 onClick 回调尚无生产挂载（grep 仅命中实现件
 * 自身及其闸口测试），故按钮动作接线 TODO(R3)；动作标签为空白时按失败态透出
 * `null`（对照 InkEmptyState.kt:40 可空入参），不编造「重试 / 去发现」类文案。
 */
class EmptyHostPortAdapter(initial: EmptyHostState) : EmptyHostPort {

    private var state: EmptyHostState = initial
    private val recorded: MutableList<EmptyHostAction> = mutableListOf()

    override fun snapshot(): EmptyHostState = state

    override fun dispatch(action: EmptyHostAction) {
        recorded += action
        when (action) {
            is EmptyHostAction.ApplyActionLabel -> state = state.copy(actionLabel = action.actionLabel)
            is EmptyHostAction.Retry -> Unit
        }
    }

    /** 映射空态类属；原样透出，不折算质感档位。 */
    fun mappedKind(): EmptyHostKind = state.kind

    /**
     * 映射动作按钮文案；空白契约失败态：标签为空白时返回 `null`
     * （对照 InkEmptyState.kt:40 `actionLabel` 可空入参），视觉侧不渲染死按钮。
     */
    fun mappedActionLabel(): String? = state.actionLabel.ifBlank { null }

    /** 已登记迁移动作快照（发生序）；只读。 */
    fun recordedActions(): List<EmptyHostAction> = recorded.toList()
}
