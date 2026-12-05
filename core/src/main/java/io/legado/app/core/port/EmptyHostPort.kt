package io.legado.app.core.port

/**
 * 空态宿主行为端口（FU-205，纯 JVM 接缝端口，实现可换）。
 *
 * 〔为什么需要它〕既有空态视觉件直绑 Compose 入参：
 * `app/src/main/java/io/legado/app/ui/components/InkEmptyState.kt:34`
 * `fun InkEmptyState(message, modifier, offline, state, compact, actionLabel, onAction)`，
 * `app/src/main/java/io/legado/app/ui/card/EmptyStateCard.kt:81`
 * `fun EmptyStateCard(kind, onAction, state, modifier)`。纯 JVM 单测无法钉
 * 「每个空态必须给一个可点动作、禁只铺『暂无数据』文案的死页」。本端口出
 * [EmptyHostState] 快照与封闭迁移动作，把空态类属与动作标签从视觉件上剥下来。
 *
 * 〔职责边界〕
 * - 本件：空态类属 + 动作标签快照 + 迁移动作；不画图标、不算布局、不装配按钮回调。
 * - 视觉侧：按快照渲染引导文案与动作按钮；按钮 onClick 接线归调用方改造单（R3）。
 *
 * 〔契约硬闸〕[EmptyHostState.actionLabel] 不得为空白：空态必须挂一个可点动作，
 * 禁死页。端口自身不兜底编造文案；空白标签由适配层判失败态（透出可空），
 * 视觉侧不得把空白标签渲染成不可点的死按钮。
 *
 * 〔纯度口径〕零 `android.*` / `io.legado.app.ui.*` import；快照不可变。
 */
interface EmptyHostPort {

    /** 当前空态快照；不可变。 */
    fun snapshot(): EmptyHostState

    /** 登记一次迁移动作；实现只记录 / 转发封闭动作，不在本方法内装配内容。 */
    fun dispatch(action: EmptyHostAction)
}

/** 空态类属；只收名，不携图标 / 色值 / 文案。 */
enum class EmptyHostKind { SHELF, SEARCH, OFFLINE, REPLY, OTHER }

/**
 * 空态快照（纯数据，不携平台句柄）。
 *
 * @param kind 空态类属；见 [EmptyHostKind]。
 * @param actionLabel 动作按钮文案；非空白契约见 [EmptyHostPort] 契约硬闸。
 */
data class EmptyHostState(
    val kind: EmptyHostKind,
    val actionLabel: String,
)

/** 空态迁移动作封闭集合；迁移规则不在本件执行，只登记意图。 */
sealed interface EmptyHostAction {

    /** 外部数据层推入新的动作标签；[actionLabel] 为目标文案。 */
    data class ApplyActionLabel(val actionLabel: String) : EmptyHostAction

    /** 用户在空态上触发重试 / 刷新意图；端口不替调用方重取数据。 */
    object Retry : EmptyHostAction
}

/**
 * 内存假件：快照可切换，动作按发生序留痕。非生产实现。
 *
 * @param initial 初始空态快照。
 */
class FakeEmptyHostPort(initial: EmptyHostState) : EmptyHostPort {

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

    /** 脚本切换快照；整体替换而非就地改字段。 */
    fun setSnapshot(next: EmptyHostState) {
        state = next
    }

    /** 已登记动作快照（发生序）；只读。 */
    fun recordedActions(): List<EmptyHostAction> = recorded.toList()
}
