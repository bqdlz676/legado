package io.legado.app.core.host.interact

/**
 * 卡片交互相位状态机（core 纯 JVM 内核 · 事件驱动的封闭相位迁移）。
 *
 * 〔为什么需要本文件〕既有 `core/host/card/CardHostReducer` 管单卡的选中 / 展开布尔与
 * 降级态；本契约只管**手势相位**：点按 / 长按 / 展开 / 收起 / 拖拽起止 / 取消 / 超时
 * 如何在六个相位之间迁移，以及三条跨卡 / 跨手势硬规则——同屏仅一张展开（互斥让位）、
 * 长按与拖拽互斥、拖拽中禁止展开。视觉层（Compose 手势识别、长按计时、拖拽阈值、超时
 * 调度）不许自己改相位，只能把原始手势翻成 [CardInteractionEvent] 交给 [apply]，
 * 按返回的 [Transition] 落下一步。
 *
 * 〔纯函数承诺〕[apply] 不读全局、不调平台 API、不起定时器、不取随机数；时钟由入参
 * `now`（毫秒时间戳）显式传入，同一 `(snapshot, event, now)` 多次调用结果逐位一致；
 * 输入快照不被改写，所有迁移产出新的 [InteractionSnapshot]。core 不 import
 * `android.*` / `androidx.*` / `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔边界口径〕未知卡片、归属错位、拖拽未起即止、超时未登记、非法相位事件一律落
 * [Transition.Rejected] 并带原因；禁用态吞事件但把事件种类记进快照
 * [InteractionSnapshot.swallowedEvents]；禁 `null` 兜底、禁静默降级、禁空白态。
 *
 * 〔与既有 reducer 的分工〕本文件不碰 selected / visible / 内容槽顺序；那些归
 * `core/host/card/CardHostContract` / `CardHostReducer`。本单只交付相位规则与纯函数，
 * Compose 层手势接线、定时器挂载、互斥后他卡相位回退由后续单接手（见报告「未验证项」）。
 */
object CardInteractionContract {

    /**
     * 长按悬置窗口时长（毫秒）。
     *
     * 〔为什么是这个量级〕长按识别成功后进入 [CardPhase.Pending]，等待展开确认或菜单
     * 落地；窗口内未收到确认也未被取消，超时必须回落空闲，避免卡片永久卡在悬置态。
     * 阈值集中此处定义，不在分支里散落魔法数；视觉层的长按识别时长另由手势侧端口定，
     * 本常数只约束 Pending 到回落的等待窗口。
     */
    const val PENDING_TIMEOUT_MILLIS: Long = 1500L

    /**
     * 卡片交互相位封闭集合。
     *
     * [Idle] 初始空闲：从未展开过的常态；[Collapsed] 收起稳定态：经历过展开后被收起，
     * 与 Idle 放行口径相同，但保留「曾展开」语义供视觉侧决定收起动画起点；[Expanded]
     * 展开态（同屏至多一张处于此态）；[Dragging] 拖拽中；[Pending] 长按悬置等待确认；
     * [Disabled] 禁用终态：吞一切事件，仅留记录。
     */
    enum class CardPhase {
        /** 初始空闲：从未展开过的常态。 */
        Idle,

        /** 收起稳定态：经历过展开后被收起，放行口径同 Idle，保留「曾展开」语义。 */
        Collapsed,

        /** 展开态：同屏至多一张处于此态。 */
        Expanded,

        /** 拖拽中：手势归拖拽通道，禁止展开与长按。 */
        Dragging,

        /** 长按悬置：等待展开确认，挂超时登记，窗口到期回落。 */
        Pending,

        /** 禁用终态：吞一切事件，仅留吞事件记录。 */
        Disabled,
    }

    /**
     * 交互快照：不可变，视觉侧只读它来画，不得就地改相位。
     *
     * @param cardId 本快照归属卡片标识；事件归属卡与之一致才受理（归属错位显式拒绝）
     * @param phase 当前交互相位
     * @param knownCards 同屏已登记卡片标识集合；事件卡不在此集合视为未知卡片
     * @param expandedCardId 当前同屏展开的卡片标识；null = 无展开卡；本卡展开时为本卡 id
     * @param pendingUntil 悬置登记的超时时刻戳（毫秒）；null = 未挂超时，Timeout 事件据此闸别
     * @param lastYieldedCardId 最近一次互斥让位中被挤下的卡片标识；null = 尚未发生让位
     * @param swallowedEvents 禁用态被吞事件种类名清单（按发生顺序追加，纯留痕不改相位）
     */
    data class InteractionSnapshot(
        val cardId: String,
        val phase: CardPhase,
        val knownCards: Set<String>,
        val expandedCardId: String?,
        val pendingUntil: Long?,
        val lastYieldedCardId: String?,
        val swallowedEvents: List<String>,
    ) {
        companion object {
            /**
             * 初始快照：空闲、无展开卡、未挂超时、无让位记录、无吞事件留痕。
             *
             * @param cardId 本卡标识
             * @param knownCards 同屏已登记卡片标识集合（含本卡）
             */
            fun initial(cardId: String, knownCards: Set<String>): InteractionSnapshot =
                InteractionSnapshot(
                    cardId = cardId,
                    phase = CardPhase.Idle,
                    knownCards = knownCards,
                    expandedCardId = null,
                    pendingUntil = null,
                    lastYieldedCardId = null,
                    swallowedEvents = emptyList(),
                )
        }
    }

    /**
     * 用户输入被视觉侧翻译出的事件；状态机只认这一封闭集合。
     *
     * [cardId] 事件归属卡；[kind] 事件种类名（留痕与原因文案用，core 不解释文案排版）。
     */
    sealed interface CardInteractionEvent {
        val cardId: String
        val kind: String

        /** 整卡点按；Idle / Collapsed 受理，不改展开结论。 */
        data class Tap(override val cardId: String) : CardInteractionEvent {
            override val kind: String = "Tap"
        }

        /** 长按识别成功；进入悬置等待展开确认，与拖拽互斥。 */
        data class LongPress(override val cardId: String) : CardInteractionEvent {
            override val kind: String = "LongPress"
        }

        /** 展开请求；落地时触发同屏互斥，他卡显式让位。 */
        data class Expand(override val cardId: String) : CardInteractionEvent {
            override val kind: String = "Expand"
        }

        /** 收起请求；仅展开态受理，回落到收起稳定态。 */
        data class Collapse(override val cardId: String) : CardInteractionEvent {
            override val kind: String = "Collapse"
        }

        /** 拖拽开始；仅空闲 / 收起态可起拖，起拖后禁止展开与长按。 */
        data class DragStart(override val cardId: String) : CardInteractionEvent {
            override val kind: String = "DragStart"
        }

        /** 拖拽结束；仅拖拽中受理，未起拖即止显式拒绝。 */
        data class DragEnd(override val cardId: String) : CardInteractionEvent {
            override val kind: String = "DragEnd"
        }

        /** 外部打断（滚动拦截 / 遮罩点击 / 手势取消等）；可打断拖拽、悬置、展开。 */
        data class Cancel(override val cardId: String, val reason: String) : CardInteractionEvent {
            override val kind: String = "Cancel"
        }

        /** 超时回落；仅已登记超时的悬置态可受理，未登记显式拒绝。 */
        data class Timeout(override val cardId: String) : CardInteractionEvent {
            override val kind: String = "Timeout"
        }
    }

    /**
     * 迁移结果封闭四态：合法转移 / 合法忽略 / 互斥让位 / 显式拒绝。
     *
     * [Transitioned] 相位发生了确定转移，[next] 为迁移后快照，[cause] 转移原因；
     * [Ignored] 事件合法但相位无变化，[next] 为原样快照（禁用分支在其上追加吞事件留痕），
     * [reason] 说明忽略口径；[ConflictResolved] 本卡展开挤掉同屏展开卡，[yieldedCardId]
     * 为让位卡，[next] 为本卡展开后的快照，他卡相位回退由宿主收到结果后另行派发；
     * [Rejected] 非法事件 / 未知卡片 / 归属错位 / 拖拽未起即止 / 超时未登记，[reason]
     * 可回源核对，不产出新快照。
     */
    sealed interface Transition {
        /** 合法转移：next 为迁移后快照，cause 记录转移路径（供日志与测试断言）。 */
        data class Transitioned(
            val next: InteractionSnapshot,
            val cause: String,
        ) : Transition

        /** 合法忽略：事件被规则接纳但相位不变；next 为原样快照（禁用分支追加留痕）。 */
        data class Ignored(
            val next: InteractionSnapshot,
            val reason: String,
        ) : Transition

        /** 互斥让位：本卡展开，yieldedCardId 为被挤下的同屏展开卡；next 为本卡新快照。 */
        data class ConflictResolved(
            val next: InteractionSnapshot,
            val yieldedCardId: String,
        ) : Transition

        /** 显式拒绝：非法 / 越界事件；reason 带拒绝分支与上下文，禁静默丢弃。 */
        data class Rejected(val reason: String) : Transition
    }

    /**
     * 纯函数迁移：快照 + 事件 + 当前时刻 → 封闭结果。
     *
     * 闸别顺序（前置闸命中即返回，不继续向下折算）：
     * ① 卡片标识空白 → 拒绝；② 未知卡片（不在 knownCards）→ 拒绝；
     * ③ 事件归属卡与快照主卡错位 → 拒绝；④ 禁用终态吞事件并留痕 → 忽略；
     * ⑤ 按事件种类 × 当前相位套迁移规则；超时 / 拖拽另有各自登记闸与起手闸。
     */
    fun apply(
        snapshot: InteractionSnapshot,
        event: CardInteractionEvent,
        now: Long,
    ): Transition {
        val cardId = event.cardId.trim()
        if (cardId.isEmpty()) {
            return Transition.Rejected("卡片标识空白：事件 ${event.kind} 未带可定位的卡片标识")
        }
        if (cardId !in snapshot.knownCards) {
            return Transition.Rejected("未知卡片：「$cardId」不在同屏登记集合 ${snapshot.knownCards}")
        }
        if (cardId != snapshot.cardId) {
            return Transition.Rejected(
                "事件归属错位：事件卡「$cardId」与快照主卡「${snapshot.cardId}」不一致",
            )
        }

        // ④ 禁用终态闸：吞一切事件，相位原样，事件种类追加进留痕清单；不转出 Disabled。
        if (snapshot.phase == CardPhase.Disabled) {
            val recorded = snapshot.copy(
                swallowedEvents = snapshot.swallowedEvents + event.kind,
            )
            return Transition.Ignored(recorded, "禁用态吞事件：${event.kind} 不改变相位，已记入 swallowedEvents")
        }

        return when (event) {
            is CardInteractionEvent.Tap -> onTap(snapshot, event)
            is CardInteractionEvent.LongPress -> onLongPress(snapshot, event, now)
            is CardInteractionEvent.Expand -> onExpand(snapshot, event)
            is CardInteractionEvent.Collapse -> onCollapse(snapshot, event)
            is CardInteractionEvent.DragStart -> onDragStart(snapshot, event)
            is CardInteractionEvent.DragEnd -> onDragEnd(snapshot, event)
            is CardInteractionEvent.Cancel -> onCancel(snapshot, event)
            is CardInteractionEvent.Timeout -> onTimeout(snapshot, event, now)
        }
    }

    /** 点按：空闲 / 收起受理但不改相位；展开态点按不收起（收起只走 Collapse / Cancel）；悬置 / 拖拽中点按非法。 */
    private fun onTap(
        snapshot: InteractionSnapshot,
        event: CardInteractionEvent.Tap,
    ): Transition = when (snapshot.phase) {
        CardPhase.Idle, CardPhase.Collapsed ->
            Transition.Ignored(snapshot, "点按受理：相位保持 ${snapshot.phase}，展开结论不动")
        CardPhase.Expanded ->
            Transition.Ignored(snapshot, "展开态点按不收起：收起走 Collapse / Cancel 事件")
        CardPhase.Pending ->
            Transition.Rejected("悬置态点按非法：Pending 等待展开确认或超时，点按不打断")
        CardPhase.Dragging ->
            Transition.Rejected("拖拽中点按非法：Dragging 期间手势归拖拽通道")
        CardPhase.Disabled ->
            Transition.Ignored(snapshot, "禁用态点按被吞")
    }

    /** 长按：空闲 / 收起进入悬置并登记超时；拖拽 / 悬置长按互斥非法；展开态重复长按幂等。 */
    private fun onLongPress(
        snapshot: InteractionSnapshot,
        event: CardInteractionEvent.LongPress,
        now: Long,
    ): Transition = when (snapshot.phase) {
        CardPhase.Idle, CardPhase.Collapsed -> {
            val pending = snapshot.copy(
                phase = CardPhase.Pending,
                pendingUntil = now + PENDING_TIMEOUT_MILLIS,
            )
            Transition.Transitioned(pending, "长按：进入悬置等待展开确认")
        }
        CardPhase.Pending ->
            Transition.Rejected("悬置态重复长按非法：长按识别已在进行，不二次登记")
        CardPhase.Dragging ->
            Transition.Rejected("长按与拖拽互斥：Dragging 期间不得再触发长按")
        CardPhase.Expanded ->
            Transition.Ignored(snapshot, "展开态重复长按幂等：相位保持 Expanded")
        CardPhase.Disabled ->
            Transition.Ignored(snapshot, "禁用态长按被吞")
    }

    /**
     * 展开：悬置确认落地或空闲 / 收起直接展开；落地前查同屏互斥——已有他卡展开则让位，
     * 结果落 [Transition.ConflictResolved] 并记录让位卡；拖拽中禁止展开。
     */
    private fun onExpand(
        snapshot: InteractionSnapshot,
        event: CardInteractionEvent.Expand,
    ): Transition {
        if (snapshot.phase == CardPhase.Dragging) {
            return Transition.Rejected("拖拽中禁止展开：Dragging 期间 Expand 不落地")
        }
        if (snapshot.phase == CardPhase.Expanded) {
            return Transition.Ignored(snapshot, "展开态重复展开幂等：相位保持 Expanded")
        }
        if (snapshot.phase == CardPhase.Disabled) {
            return Transition.Ignored(snapshot, "禁用态展开请求被吞")
        }

        val peer = snapshot.expandedCardId
        val expanded = snapshot.copy(
            phase = CardPhase.Expanded,
            expandedCardId = snapshot.cardId,
            pendingUntil = null,
        )
        return if (peer != null && peer != snapshot.cardId) {
            Transition.ConflictResolved(
                next = expanded.copy(lastYieldedCardId = peer),
                yieldedCardId = peer,
            )
        } else {
            Transition.Transitioned(expanded, "展开：本卡进入 Expanded")
        }
    }

    /** 收起：仅展开态受理，回落收起稳定态并清空同屏展开标记；其余态收起幂等或非法。 */
    private fun onCollapse(
        snapshot: InteractionSnapshot,
        event: CardInteractionEvent.Collapse,
    ): Transition = when (snapshot.phase) {
        CardPhase.Expanded -> {
            val collapsed = snapshot.copy(
                phase = CardPhase.Collapsed,
                expandedCardId = if (snapshot.expandedCardId == snapshot.cardId) null
                else snapshot.expandedCardId,
            )
            Transition.Transitioned(collapsed, "收起：Expanded 回落 Collapsed")
        }
        CardPhase.Idle, CardPhase.Collapsed ->
            Transition.Ignored(snapshot, "未展开态收起幂等：相位保持 ${snapshot.phase}")
        CardPhase.Pending ->
            Transition.Rejected("悬置态收起非法：Pending 走 Cancel 或 Timeout 退出")
        CardPhase.Dragging ->
            Transition.Rejected("拖拽中收起非法：Dragging 先 DragEnd / Cancel 退出")
        CardPhase.Disabled ->
            Transition.Ignored(snapshot, "禁用态收起请求被吞")
    }

    /** 拖拽开始：仅空闲 / 收起可起拖；悬置（长按通道）与拖拽中重复起拖非法；展开态先收起再拖。 */
    private fun onDragStart(
        snapshot: InteractionSnapshot,
        event: CardInteractionEvent.DragStart,
    ): Transition = when (snapshot.phase) {
        CardPhase.Idle, CardPhase.Collapsed ->
            Transition.Transitioned(snapshot.copy(phase = CardPhase.Dragging), "拖拽开始：进入 Dragging")
        CardPhase.Pending ->
            Transition.Rejected("长按与拖拽互斥：Pending 悬置中不得起拖")
        CardPhase.Dragging ->
            Transition.Rejected("拖拽中重复起拖非法：拖拽未结束不得二次 DragStart")
        CardPhase.Expanded ->
            Transition.Rejected("展开态起拖非法：先 Collapse / Cancel 收起再进入拖拽")
        CardPhase.Disabled ->
            Transition.Ignored(snapshot, "禁用态拖拽开始被吞")
    }

    /** 拖拽结束：仅拖拽中受理，回弹空闲；非拖拽态收到结束即「拖拽未起即止」显式拒绝。 */
    private fun onDragEnd(
        snapshot: InteractionSnapshot,
        event: CardInteractionEvent.DragEnd,
    ): Transition = when (snapshot.phase) {
        CardPhase.Dragging ->
            Transition.Transitioned(snapshot.copy(phase = CardPhase.Idle), "拖拽结束：回弹空闲")
        CardPhase.Disabled ->
            Transition.Ignored(snapshot, "禁用态拖拽结束被吞")
        else ->
            Transition.Rejected(
                "拖拽未起即止：当前相位 ${snapshot.phase} 不在 Dragging，收到 DragEnd 无对应起手",
            )
    }

    /** 取消：打断拖拽 / 悬置 / 展开；空闲 / 收起无可取消；禁用态吞掉。 */
    private fun onCancel(
        snapshot: InteractionSnapshot,
        event: CardInteractionEvent.Cancel,
    ): Transition = when (snapshot.phase) {
        CardPhase.Dragging ->
            Transition.Transitioned(
                snapshot.copy(phase = CardPhase.Idle),
                "取消：打断拖拽回空闲（原因：${event.reason}）",
            )
        CardPhase.Pending ->
            Transition.Transitioned(
                snapshot.copy(phase = CardPhase.Idle, pendingUntil = null),
                "取消：打断悬置回空闲（原因：${event.reason}）",
            )
        CardPhase.Expanded ->
            Transition.Transitioned(
                snapshot.copy(
                    phase = CardPhase.Collapsed,
                    expandedCardId = if (snapshot.expandedCardId == snapshot.cardId) null
                    else snapshot.expandedCardId,
                ),
                "取消：收起展开卡（原因：${event.reason}）",
            )
        CardPhase.Idle, CardPhase.Collapsed ->
            Transition.Ignored(snapshot, "空闲 / 收起态无可取消：忽略 Cancel（原因：${event.reason}）")
        CardPhase.Disabled ->
            Transition.Ignored(snapshot, "禁用态取消事件被吞")
    }

    /**
     * 超时回落：先查登记闸——未挂超时（pendingUntil 为 null）显式拒绝；再查到点闸——
     * 时刻未到忽略；到点则悬置回落空闲并清登记。相位与登记漂移按未登记拒绝。
     */
    private fun onTimeout(
        snapshot: InteractionSnapshot,
        event: CardInteractionEvent.Timeout,
        now: Long,
    ): Transition {
        val registeredUntil = snapshot.pendingUntil
            ?: return Transition.Rejected(
                "超时未登记：卡片「${snapshot.cardId}」未挂悬置超时，Timeout 无对应登记",
            )
        if (snapshot.phase != CardPhase.Pending) {
            return Transition.Rejected(
                "超时登记与相位漂移：登记时刻 $registeredUntil 但相位为 ${snapshot.phase}，按未登记拒绝",
            )
        }
        if (now < registeredUntil) {
            return Transition.Ignored(
                snapshot,
                "超时未到点：当前 $now 早于登记时刻 $registeredUntil，继续悬置",
            )
        }
        val settled = snapshot.copy(phase = CardPhase.Idle, pendingUntil = null)
        return Transition.Transitioned(settled, "超时回落：Pending 等待窗口到期，回空闲")
    }
}
