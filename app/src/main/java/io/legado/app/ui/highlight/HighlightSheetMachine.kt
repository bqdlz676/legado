package io.legado.app.ui.highlight

/**
 * 高亮半屏 Sheet 内容 / 阶段状态机：纯函数、零平台依赖，只做状态迁移裁决与竞态收口，
 * 不触摸数据源、线程调度与视图组合。
 *
 * 为什么存在：高亮清单 Sheet 的「加载 / 空 / 错误 / 默认 / 展开 / 收起」六态与拖拽手势
 * 必须收敛到一处可单测的纯逻辑；连点同档手势、快速开关、离场动画中断三类竞态由迁移表
 * 显式拒收或回弹，不靠延时掩盖。本对象不持有可变状态，同一输入重复调用逐字段一致。
 *
 * 职责边界（与既有 ReaderSheet 族不重叠）：
 *  - 宿主级开合判重、代次闸、离场两段式摘子树归 `ui/book/read/ink/ReaderSheetState` /
 *    `ReaderSheetGuard` / `ReaderSheetExitGate`；本机器只管 Sheet 挂载后的内容态与高度阶段。
 *  - 区间命中、重叠归并、档位裁决分别归 [HighlightHitResolver] / [HighlightMergePlanner] /
 *    [HighlightPriorityResolver]；本机器只消费其产出的 [HighlightSheetItem]，不另做命中或合并。
 *
 * 竞态口径：
 *  - 连点：目标阶段与当前阶段相同的手势不迁移，计数 +1，状态本体不变（幂等）。
 *  - 快速开关：在场态收到关闭手势先入 [HighlightSheetState.Dismissing]；此段阶段 / 刷新 /
 *    重复关闭事件上锁，收束才落 [HighlightSheetState.Closed]，回弹恢复起手快照。
 *  - 离场动画中断：[HighlightSheetEvent.DismissDragCancel] 从过渡态恢复 [previous]，
 *    不丢条目、不重置拒收计数。
 */
object HighlightSheetMachine {

    /** 初始态：会话未挂载；宿主首次打开点下发 [HighlightSheetEvent.Open]。 */
    fun initial(): HighlightSheetState = HighlightSheetState.Closed()

    /**
     * 事件归约：把归一后的事件按迁移表折算到下一态；非法迁移原样保留当前态并累计拒收留痕。
     *
     * @param event 归一后的手势 / 数据回调事件。
     * @param current 当前状态。
     */
    fun reduce(event: HighlightSheetEvent, current: HighlightSheetState): HighlightSheetState =
        when (current) {
            is HighlightSheetState.Closed -> closed(event, current)
            is HighlightSheetState.Loading -> loading(event, current)
            is HighlightSheetState.Default -> loaded(event, current, HighlightSheetStage.DEFAULT)
            is HighlightSheetState.Expanded -> loaded(event, current, HighlightSheetStage.EXPANDED)
            is HighlightSheetState.Collapsed -> loaded(event, current, HighlightSheetStage.COLLAPSED)
            is HighlightSheetState.Empty -> empty(event, current)
            is HighlightSheetState.Error -> error(event, current)
            is HighlightSheetState.Dismissing -> dismissing(event, current)
        }

    /** 关闭终态：仅 Open 放行重开会话；其余事件拒收。 */
    private fun closed(
        event: HighlightSheetEvent,
        current: HighlightSheetState.Closed,
    ): HighlightSheetState = when (event) {
        HighlightSheetEvent.Open -> HighlightSheetState.Loading()
        else -> reject(current, HighlightSheetRejectReason.SESSION_CLOSED, "会话已关闭，事件 ${eventName(event)} 被拒收")
    }

    /** 加载中：只认成功 / 失败回调；阶段、手势、重试事件拒收。 */
    private fun loading(
        event: HighlightSheetEvent,
        current: HighlightSheetState.Loading,
    ): HighlightSheetState = when (event) {
        is HighlightSheetEvent.LoadSucceeded ->
            if (event.items.isEmpty()) {
                HighlightSheetState.Empty(current.rejectedCount, current.lastRejected)
            } else {
                HighlightSheetState.Default(event.items, current.rejectedCount, current.lastRejected)
            }

        is HighlightSheetEvent.LoadFailed ->
            HighlightSheetState.Error(event.reason, event.message, current.rejectedCount, current.lastRejected)

        else -> reject(current, HighlightSheetRejectReason.NOT_LOADABLE_STAGE, "加载中，事件 ${eventName(event)} 被拒收")
    }

    /** 在场有内容态：阶段手势 / 刷新 / 离场起手放行；重复打开、重试、离场回调拒收。 */
    private fun loaded(
        event: HighlightSheetEvent,
        current: HighlightSheetState,
        stage: HighlightSheetStage,
    ): HighlightSheetState {
        val items = loadedItems(current)
        return when (event) {
            HighlightSheetEvent.Expand ->
                if (stage == HighlightSheetStage.EXPANDED) {
                    reject(current, HighlightSheetRejectReason.ALREADY_IN_STAGE, "已在展开态，重复展开手势不迁移")
                } else {
                    toStage(current, HighlightSheetStage.EXPANDED, items)
                }

            HighlightSheetEvent.Collapse ->
                if (stage == HighlightSheetStage.COLLAPSED) {
                    reject(current, HighlightSheetRejectReason.ALREADY_IN_STAGE, "已在收起态，重复收起手势不迁移")
                } else {
                    toStage(current, HighlightSheetStage.COLLAPSED, items)
                }

            HighlightSheetEvent.RestoreDefault ->
                if (stage == HighlightSheetStage.DEFAULT) {
                    reject(current, HighlightSheetRejectReason.ALREADY_IN_STAGE, "已在默认态，重复回默认手势不迁移")
                } else {
                    toStage(current, HighlightSheetStage.DEFAULT, items)
                }

            is HighlightSheetEvent.LoadSucceeded ->
                if (event.items.isEmpty()) {
                    HighlightSheetState.Empty(current.rejectedCount, current.lastRejected)
                } else {
                    toStage(current, stage, event.items)
                }

            is HighlightSheetEvent.LoadFailed ->
                HighlightSheetState.Error(
                    event.reason,
                    event.message,
                    current.rejectedCount,
                    current.lastRejected,
                )

            HighlightSheetEvent.DismissDragStart ->
                HighlightSheetState.Dismissing(current, current.rejectedCount, current.lastRejected)

            HighlightSheetEvent.Open ->
                reject(current, HighlightSheetRejectReason.ALREADY_OPEN, "会话已在场，重复打开请求被拒收")

            HighlightSheetEvent.Retry ->
                reject(current, HighlightSheetRejectReason.RETRY_NOT_ALLOWED, "在场有内容态不发起重试")

            HighlightSheetEvent.DismissDragCancel ->
                reject(current, HighlightSheetRejectReason.NOT_LOADABLE_STAGE, "未进入离场过渡态，回弹回调无起点快照")

            HighlightSheetEvent.DismissDragComplete ->
                reject(current, HighlightSheetRejectReason.NOT_LOADABLE_STAGE, "未进入离场过渡态，收束回调无起点快照")
        }
    }

    /** 空态：重试与离场起手放行；阶段切换拒收。 */
    private fun empty(
        event: HighlightSheetEvent,
        current: HighlightSheetState.Empty,
    ): HighlightSheetState = when (event) {
        HighlightSheetEvent.Retry -> HighlightSheetState.Loading()
        HighlightSheetEvent.DismissDragStart ->
            HighlightSheetState.Dismissing(current, current.rejectedCount, current.lastRejected)
        HighlightSheetEvent.Open ->
            reject(current, HighlightSheetRejectReason.ALREADY_OPEN, "会话已在场，重复打开请求被拒收")
        else -> reject(current, HighlightSheetRejectReason.NOT_LOADABLE_STAGE, "空态不接纳事件 ${eventName(event)}")
    }

    /** 错误态：重试与离场起手放行；阶段切换拒收。 */
    private fun error(
        event: HighlightSheetEvent,
        current: HighlightSheetState.Error,
    ): HighlightSheetState = when (event) {
        HighlightSheetEvent.Retry -> HighlightSheetState.Loading()
        HighlightSheetEvent.DismissDragStart ->
            HighlightSheetState.Dismissing(current, current.rejectedCount, current.lastRejected)
        HighlightSheetEvent.Open ->
            reject(current, HighlightSheetRejectReason.ALREADY_OPEN, "会话已在场，重复打开请求被拒收")
        else -> reject(current, HighlightSheetRejectReason.NOT_LOADABLE_STAGE, "错误态不接纳事件 ${eventName(event)}")
    }

    /** 离场过渡态：仅回弹 / 收束放行；其余事件上锁。 */
    private fun dismissing(
        event: HighlightSheetEvent,
        current: HighlightSheetState.Dismissing,
    ): HighlightSheetState = when (event) {
        HighlightSheetEvent.DismissDragCancel -> current.previous
        HighlightSheetEvent.DismissDragComplete -> HighlightSheetState.Closed()
        else -> reject(current, HighlightSheetRejectReason.DISMISSING_LOCK, "离场动画中，事件 ${eventName(event)} 被锁")
    }

    /** 在场态条目提取；非在场态不应进入本路径，返回空列表防御。 */
    private fun loadedItems(state: HighlightSheetState): List<HighlightSheetItem> = when (state) {
        is HighlightSheetState.Default -> state.items
        is HighlightSheetState.Expanded -> state.items
        is HighlightSheetState.Collapsed -> state.items
        else -> emptyList()
    }

    /** 按目标阶段重建在场态；保留拒收计数与最近留痕，条目用新清单。 */
    private fun toStage(
        current: HighlightSheetState,
        stage: HighlightSheetStage,
        items: List<HighlightSheetItem>,
    ): HighlightSheetState = when (stage) {
        HighlightSheetStage.COLLAPSED ->
            HighlightSheetState.Collapsed(items, current.rejectedCount, current.lastRejected)

        HighlightSheetStage.DEFAULT ->
            HighlightSheetState.Default(items, current.rejectedCount, current.lastRejected)

        HighlightSheetStage.EXPANDED ->
            HighlightSheetState.Expanded(items, current.rejectedCount, current.lastRejected)
    }

    /** 拒收留痕：状态本体不变，计数 +1 并记录最近归类；Closed 为固定终态不累计。 */
    private fun reject(
        current: HighlightSheetState,
        reason: HighlightSheetRejectReason,
        message: String,
    ): HighlightSheetState {
        val rejection = HighlightSheetRejection(reason, message)
        val count = current.rejectedCount + 1
        return when (current) {
            is HighlightSheetState.Closed -> current.copy(rejectedCount = count, lastRejected = rejection)
            is HighlightSheetState.Loading -> current.copy(rejectedCount = count, lastRejected = rejection)
            is HighlightSheetState.Default -> current.copy(rejectedCount = count, lastRejected = rejection)
            is HighlightSheetState.Expanded -> current.copy(rejectedCount = count, lastRejected = rejection)
            is HighlightSheetState.Collapsed -> current.copy(rejectedCount = count, lastRejected = rejection)
            is HighlightSheetState.Empty -> current.copy(rejectedCount = count, lastRejected = rejection)
            is HighlightSheetState.Error -> current.copy(rejectedCount = count, lastRejected = rejection)
            is HighlightSheetState.Dismissing -> current.copy(rejectedCount = count, lastRejected = rejection)
        }
    }

    /** 事件名留痕用；不匹配字符串做分支判断。 */
    private fun eventName(event: HighlightSheetEvent): String = when (event) {
        HighlightSheetEvent.Open -> "Open"
        is HighlightSheetEvent.LoadSucceeded -> "LoadSucceeded"
        is HighlightSheetEvent.LoadFailed -> "LoadFailed"
        HighlightSheetEvent.Expand -> "Expand"
        HighlightSheetEvent.Collapse -> "Collapse"
        HighlightSheetEvent.RestoreDefault -> "RestoreDefault"
        HighlightSheetEvent.Retry -> "Retry"
        HighlightSheetEvent.DismissDragStart -> "DismissDragStart"
        HighlightSheetEvent.DismissDragCancel -> "DismissDragCancel"
        HighlightSheetEvent.DismissDragComplete -> "DismissDragComplete"
    }
}
