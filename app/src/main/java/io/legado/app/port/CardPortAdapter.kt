package io.legado.app.port

import io.legado.app.core.port.CardAction
import io.legado.app.core.port.CardKind
import io.legado.app.core.port.CardPhase
import io.legado.app.core.port.CardPort
import io.legado.app.core.port.CardState

/**
 * [CardPort] 的 app 侧桥接实现：把端口快照 / 迁移动作接到既有 InkCard 视觉件。
 *
 * 〔既有实现命中行·查重留痕〕
 * - `app/src/main/java/io/legado/app/ui/components/InkCard.kt:40`
 *   `enum class InkCardVariant { ELEVATED, GLASS, OUTLINE }` 三变体；
 * - `InkCard.kt:43-55` 主重载：modifier / title / subtitle / variant / enabled /
 *   loading / empty / offline / deleting / onClick / content 入参；
 * - `InkCard.kt:57-62` 手势闸：rememberInkGesture(enabled, loading, empty, offline)。
 *
 * 〔接线口径〕本 Adapter 只做端口快照 ↔ InkCard 入参的映射；不在回调里装配卡片内容、
 * 不算卡片高度。Compose 绑定点留待调用方改造单按 R3 处理，本件不改既有调用行。
 *
 * 〔未命中显式失败〕既有 `InkCard` 无外部调用点（grep `InkCard(` 仅命中实现件自身），
 * 故本适配器暂无生产挂载；映射方法按既有入参槽预留，视觉接入 TODO，不自造变体档。
 */
class CardPortAdapter(initial: CardState) : CardPort {

    private var state: CardState = initial
    private val recorded: MutableList<CardAction> = mutableListOf()

    override fun snapshot(): CardState = state

    override fun dispatch(action: CardAction) {
        recorded += action
        when (action) {
            is CardAction.ToggleExpanded -> state = state.copy(expanded = action.expanded)
            is CardAction.ApplyPhase -> state = state.copy(
                phase = action.phase,
                loading = action.phase == CardPhase.LOADING,
            )
        }
    }

    /** 映射类属：对照 InkCardVariant 三变体（InkCard.kt:40）；类属名原样透出。 */
    fun mappedKind(): CardKind = state.kind

    /** 映射加载闸：快照 loading 位或五态为 LOADING（对照 InkCard.kt:59 loading 入参）。 */
    fun mappedLoading(): Boolean = state.loading || state.phase == CardPhase.LOADING

    /** 映射空态闸：五态为 EMPTY（对照 InkCard.kt:60 empty 入参 / :112 InkEmptyState 分支）。 */
    fun mappedEmpty(): Boolean = state.phase == CardPhase.EMPTY

    /** 映射错误口径；`null` = 无错误，对应既有件未暴露的错误角标槽（TODO 接线）。 */
    fun errorLabel(): String? = state.error

    /** 已登记迁移动作快照（发生序）；只读。 */
    fun recordedActions(): List<CardAction> = recorded.toList()
}
