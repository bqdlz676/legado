package io.legado.app.ui.tool.party

import io.legado.app.ui.map.crossing.model.BranchSnapshot

/**
 * D19 模块入口与路由对接层（契约 D19：消费方 D21 党史卡片 · U12 四渡赤水反事实）。
 *
 * 职责：持有专题进入 / 退出状态、当前选中节点、发现页卡片点击接线；只读引用 crossing 引擎的
 * [BranchSnapshot] 模型承接推演分支存档，不反向改动 crossing 包内任何类型。
 * 适用条件：本层不新建 Activity / Fragment、不改既有页面；跳转由接线层（发现页 D21）注入回调完成。
 */

/** 入口动作结果：Opened 已进入专题；RejectedDegraded 类别不可交付（DEGRADED / EMPTY）；Exited 已退出。 */
sealed interface PartyEntryResult {
    data object Opened : PartyEntryResult
    data object RejectedDegraded : PartyEntryResult
    data object Exited : PartyEntryResult
}

/**
 * 党史专题入口状态机（单实例口径，由 D21 接线层持有；本类不做并发加锁，调用侧在主线程调度）。
 *
 * 状态不变量：
 * - [active] 为 true 时 [currentModel] 非空且模型 [PartyTopicModel.ready] 为 true；
 * - 不可交付类别进入被拒，不改变上一次已进入的专题状态；
 * - [selectedNodeId] 必须命中当前模型节点表，未命中不保留旧选中。
 */
class PartyEntry {

    /** 是否已在专题内。 */
    var active: Boolean = false
        private set

    /** 当前选中节点锚点；未选 / 已退出为 null。 */
    var selectedNodeId: String? = null
        private set

    private var model: PartyTopicModel? = null
    private var attachedSnapshot: BranchSnapshot? = null
    private var discoverCardClick: (() -> Unit)? = null

    /**
     * 进入专题。模型不可交付（DEGRADED / EMPTY）返回 [PartyEntryResult.RejectedDegraded]，
     * 不挂载模型、不清除上一次状态；READY 模型落位后进入专题态。
     */
    fun enter(model: PartyTopicModel): PartyEntryResult {
        if (!model.ready) return PartyEntryResult.RejectedDegraded
        this.model = model
        active = true
        selectedNodeId = null
        attachedSnapshot = null
        return PartyEntryResult.Opened
    }

    /** 退出专题：清空模型 / 选中 / 分支存档；发现页卡片接线回调保留，供下次进入复用。 */
    fun exit(): PartyEntryResult {
        active = false
        selectedNodeId = null
        model = null
        attachedSnapshot = null
        return PartyEntryResult.Exited
    }

    /**
     * 选中节点；id 命中当前模型节点表时落位并返回节点，未命中返回 null 且不改动既有选中。
     * 传入 null 视为取消选中。
     */
    fun selectNode(id: String?): PartyCrossingNode? {
        if (id == null) {
            selectedNodeId = null
            return null
        }
        val node = model?.nodes?.firstOrNull { it.id == id } ?: return null
        selectedNodeId = node.id
        return node
    }

    /** 当前选中节点；未选 / 已退出返回 null。 */
    fun currentNode(): PartyCrossingNode? =
        model?.nodes?.firstOrNull { it.id == selectedNodeId }

    /** 当前模型快照；未进入返回 null。 */
    fun currentModel(): PartyTopicModel? = model

    /**
     * 对接发现页党史卡片：注入点击回调；D21 手卷渲染卡片时调 [notifyDiscoverCard] 触发跳转。
     * 本方法不持有 Context、不直接 startActivity，避免耦合既有 Activity。
     */
    fun bindDiscoverCard(onClick: () -> Unit) {
        discoverCardClick = onClick
    }

    /** 触发发现页卡片接线回调；未绑定不崩。 */
    fun notifyDiscoverCard() {
        discoverCardClick?.invoke()
    }

    /**
     * 只读承接 crossing 引擎分支存档（反事实分支对比消费）；null 表示清除已挂分支。
     * 本方法不回写、不还原 crossing 引擎内部状态，仅在 D19 层留存引用供详情层读取。
     */
    fun attachBranchSnapshot(snapshot: BranchSnapshot?) {
        attachedSnapshot = snapshot
    }

    /** 已挂分支存档；未挂返回 null。 */
    fun branchSnapshot(): BranchSnapshot? = attachedSnapshot
}
