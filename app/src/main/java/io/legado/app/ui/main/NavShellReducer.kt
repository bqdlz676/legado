package io.legado.app.ui.main

/**
 * 主壳导航事件（WB05）：状态机唯一入口。
 *
 * UI / 宿主只发事件、不直接改 [NavShellState]；事件分导航（切槽 / 深链 / 返回）与
 * 浮层（开合 / 聚焦）两组，浮层开启期间导航闸口由归约器统一拒绝。
 */
sealed interface NavShellEvent {

    /** 底栏点击切槽；[source] 区分点击 / 深链来源，整快照恢复走 [RestoreSnapshot]。 */
    data class SelectTab(val tab: NavTab, val source: TabSelectionSource) : NavShellEvent

    /**
     * 深链跳转：原始槽位键名 + 可选初始检索词 / 范围。
     *
     * 键名在归约器内解析；未知键名显式拒绝并落 [NavDeepLink.Invalid]，不静默回落槽位。
     */
    data class OpenDeepLink(
        val tabKey: String,
        val searchKey: String?,
        val searchScope: String?,
    ) : NavShellEvent

    /** 壳级返回：逐层弹出返回栈；栈空或浮层未关时显式拒绝。 */
    object GoBack : NavShellEvent

    /** 打开书架下拉浮层；仅书架槽允许挂载（P-11）。 */
    object OpenOverlay : NavShellEvent

    /** 浮层输入框请求聚焦；浮层关闭时聚焦请求显式拒绝。 */
    object FocusOverlay : NavShellEvent

    /** 关闭浮层；曾聚焦则记录焦点交回书架宿主。 */
    object CloseOverlay : NavShellEvent

    /** 配置变更 / 进程重建恢复：整快照回填，不压栈、不记深链跳转。 */
    data class RestoreSnapshot(val snapshot: NavShellState) : NavShellEvent
}

/**
 * 拒绝原因：每条边界分支显式登记，禁静默吞事件、禁默认放行。
 */
enum class NavRejectReason {

    /** 浮层开启期间禁止切槽（先关浮层再导航）。 */
    OVERLAY_OPEN_BLOCKS_TAB_SWITCH,

    /** 浮层未关期间禁止壳级返回（先关浮层，浮层自身返回由书架域承接）。 */
    OVERLAY_OPEN_BLOCKS_BACK,

    /** 目标槽位未知 / 键名损坏，无法解析到在册三槽之一。 */
    UNKNOWN_TAB,

    /** 深链目标非法：槽位不可达或键名为空白。 */
    DEEP_LINK_INVALID,

    /** 返回栈已空，无可弹槽位（交宿主走双击退出判定）。 */
    BACK_STACK_EMPTY,

    /** 浮层已关闭，重复关闭属非法事件。 */
    OVERLAY_ALREADY_CLOSED,

    /** 浮层关闭态下请求聚焦，属非法事件。 */
    FOCUS_REQUEST_WHEN_CLOSED,

    /** 浮层只能挂书架槽，目标槽位不允许开浮层。 */
    OVERLAY_ON_NON_SHELF_TAB,
}

/**
 * 归约结果：接受携带新态；拒绝携带原因与原样（或仅登记边界后的）状态。
 *
 * 边界不返 null：调用方按 [Accepted] / [Rejected] 两态穷尽处理。
 */
sealed class NavReduceResult {

    /** 事件被接受，[state] 为归约后的新快照。 */
    data class Accepted(val state: NavShellState) : NavReduceResult()

    /** 事件被显式拒绝；[reason] 记录拒绝原因，[state] 为拒绝后快照。 */
    data class Rejected(val reason: NavRejectReason, val state: NavShellState) : NavReduceResult()
}

/**
 * 主壳导航归约器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 点击 / 深链切槽压栈；返回逐层弹出；恢复态整快照回填不压栈；
 *  - 浮层开启期间禁止切槽与壳级返回；浮层关闭后焦点交回书架宿主；
 *  - 深链跳转落地目标槽位，返回后回到原槽位并清深链标记；
 *  - 非法事件一律 [NavReduceResult.Rejected]，状态不做静默降级。
 */
object NavShellReducer {

    /**
     * 纯函数归约：[state] + [event] → 结果；不碰平台 / 网络 / Compose，不抛业务异常。
     */
    fun reduce(state: NavShellState, event: NavShellEvent): NavReduceResult = when (event) {
        is NavShellEvent.SelectTab -> selectTab(state, event)
        is NavShellEvent.OpenDeepLink -> openDeepLink(state, event)
        NavShellEvent.GoBack -> goBack(state)
        NavShellEvent.OpenOverlay -> openOverlay(state)
        NavShellEvent.FocusOverlay -> focusOverlay(state)
        NavShellEvent.CloseOverlay -> closeOverlay(state)
        is NavShellEvent.RestoreSnapshot -> restore(event)
    }

    /**
     * 顺序归约一串事件：被拒绝的事件不改变状态，继续喂后续事件。
     *
     * 空序列原样返回 [initial]，便于宿主回放保存的事件日志与单测空序列边界。
     */
    fun reduceAll(initial: NavShellState, events: List<NavShellEvent>): NavShellState {
        var current = initial
        for (event in events) {
            current = when (val result = reduce(current, event)) {
                is NavReduceResult.Accepted -> result.state
                is NavReduceResult.Rejected -> result.state
            }
        }
        return current
    }

    /** 压栈：离开槽位入栈尾；超 [NavShellState.MAX_BACK_STACK_DEPTH] 先淘汰最旧条目。 */
    private fun pushStack(current: List<NavTab>, leaving: NavTab): List<NavTab> {
        val next = current + leaving
        return if (next.size > NavShellState.MAX_BACK_STACK_DEPTH) next.drop(1) else next
    }

    private fun selectTab(state: NavShellState, event: NavShellEvent.SelectTab): NavReduceResult {
        if (state.isOverlayOpen) {
            return NavReduceResult.Rejected(
                NavRejectReason.OVERLAY_OPEN_BLOCKS_TAB_SWITCH,
                state,
            )
        }
        if (event.tab == state.currentTab) {
            // 幂等：已在目标槽位，不起导航、不压栈。
            return NavReduceResult.Accepted(state)
        }
        return when (event.source) {
            TabSelectionSource.RESTORED -> NavReduceResult.Accepted(
                state.copy(
                    currentTab = event.tab,
                    currentSource = TabSelectionSource.RESTORED,
                ),
            )

            TabSelectionSource.CLICK, TabSelectionSource.DEEP_LINK -> NavReduceResult.Accepted(
                state.copy(
                    currentTab = event.tab,
                    currentSource = event.source,
                    backStack = pushStack(state.backStack, state.currentTab),
                ),
            )
        }
    }

    private fun openDeepLink(state: NavShellState, event: NavShellEvent.OpenDeepLink): NavReduceResult {
        if (state.isOverlayOpen) {
            return NavReduceResult.Rejected(
                NavRejectReason.OVERLAY_OPEN_BLOCKS_TAB_SWITCH,
                state,
            )
        }
        val tab = NavTab.byKey(event.tabKey)
        if (tab == null) {
            val reason = "深链槽位键名无法解析：${event.tabKey.ifBlank { "空白" }}"
            return NavReduceResult.Rejected(
                NavRejectReason.UNKNOWN_TAB,
                state.copy(deepLink = NavDeepLink.Invalid(reason)),
            )
        }
        val target = NavDeepLink.Target(
            tab = tab,
            searchKey = event.searchKey,
            searchScope = event.searchScope,
        )
        if (tab == state.currentTab) {
            // 深链落点即当前槽位：只登记目标，不重复压栈。
            return NavReduceResult.Accepted(
                state.copy(currentSource = TabSelectionSource.DEEP_LINK, deepLink = target),
            )
        }
        return NavReduceResult.Accepted(
            state.copy(
                currentTab = tab,
                currentSource = TabSelectionSource.DEEP_LINK,
                backStack = pushStack(state.backStack, state.currentTab),
                deepLink = target,
            ),
        )
    }

    private fun goBack(state: NavShellState): NavReduceResult {
        if (state.isOverlayOpen) {
            return NavReduceResult.Rejected(NavRejectReason.OVERLAY_OPEN_BLOCKS_BACK, state)
        }
        if (state.backStack.isEmpty()) {
            return NavReduceResult.Rejected(NavRejectReason.BACK_STACK_EMPTY, state)
        }
        val previous = state.backStack.last()
        val remaining = state.backStack.dropLast(1)
        return NavReduceResult.Accepted(
            state.copy(
                currentTab = previous,
                currentSource = TabSelectionSource.CLICK,
                backStack = remaining,
                // 返回原槽位后深链标记收口，避免陈旧目标挂在恢复后的壳态上。
                deepLink = NavDeepLink.None,
            ),
        )
    }

    private fun openOverlay(state: NavShellState): NavReduceResult {
        if (state.currentTab != NavTab.BOOKSHELF) {
            return NavReduceResult.Rejected(NavRejectReason.OVERLAY_ON_NON_SHELF_TAB, state)
        }
        if (state.isOverlayOpen) {
            // 幂等：浮层已开启，重复打开不重置焦点 / 高度档。
            return NavReduceResult.Accepted(state)
        }
        return NavReduceResult.Accepted(
            state.copy(
                overlay = OverlayStage.OPENED,
                overlayHeight = OverlayHeightTier.EXPANDED,
                focusReturnedToHost = false,
            ),
        )
    }

    private fun focusOverlay(state: NavShellState): NavReduceResult {
        if (state.overlay == OverlayStage.CLOSED) {
            return NavReduceResult.Rejected(NavRejectReason.FOCUS_REQUEST_WHEN_CLOSED, state)
        }
        return NavReduceResult.Accepted(state.copy(overlay = OverlayStage.FOCUSED))
    }

    private fun closeOverlay(state: NavShellState): NavReduceResult {
        if (state.overlay == OverlayStage.CLOSED) {
            return NavReduceResult.Rejected(NavRejectReason.OVERLAY_ALREADY_CLOSED, state)
        }
        val hadFocus = state.overlay == OverlayStage.FOCUSED
        return NavReduceResult.Accepted(
            state.copy(
                overlay = OverlayStage.CLOSED,
                overlayHeight = OverlayHeightTier.COLLAPSED,
                focusReturnedToHost = hadFocus,
            ),
        )
    }

    private fun restore(event: NavShellEvent.RestoreSnapshot): NavReduceResult {
        // 恢复态整快照回填：栈历史沿用快照，不把恢复前槽位压入栈；来源强制记恢复。
        val snapshot = event.snapshot
        return NavReduceResult.Accepted(
            snapshot.copy(currentSource = TabSelectionSource.RESTORED),
        )
    }
}
