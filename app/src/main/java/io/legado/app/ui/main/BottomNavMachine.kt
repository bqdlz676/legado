package io.legado.app.ui.main

/**
 * WB110 · 底部导航每 Tab 返回栈归约器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 跨槽切槽：保留离开槽与目标槽各自页栈，离开槽入跨槽历史尾部；
 *  - 重复点当前槽：该槽页栈清回根页，回报弹出的非根层数；已在根页幂等放行（popped = 0）；
 *  - 槽内压子页：空白标识 / 达 [BottomNavState.MAX_STACK_DEPTH] 显式拒绝；
 *  - 返回键：先退当前槽页栈一层；当前槽在根页时切历史尾部相邻槽；历史也空则拒绝；
 *  - 未知槽位键名、超栈深、空栈回退、空白页标识一律 [BottomNavResult.Rejected]，
 *    状态不做静默降级；
 *  - 同输入同态归约结果一致；集合按 [NavTab.defaultOrder] 固定序，结果不依赖 hash 序。
 *
 * 分域：本件只管壳级三槽页栈与跨槽历史；槽位枚举复用 WB05 [NavTab]，切槽动效方向 /
 * 去抖归 WB46 [TabTransitionMachine]，书架下拉浮层归 WB05 [NavShellReducer]，阅读页 /
 * 地图壳二级栈由其自身 finish 链路承接，本件不干预。
 */
object BottomNavMachine {

    /**
     * 纯函数归约：[state] + [event] → 结果；不碰平台 / 网络 / Compose，不抛业务异常。
     */
    fun reduce(state: BottomNavState, event: BottomNavEvent): BottomNavResult = when (event) {
        is BottomNavEvent.SelectTab -> selectTab(state, event.tab)
        is BottomNavEvent.SelectTabByKey -> selectByKey(state, event.tabKey)
        is BottomNavEvent.OpenPage -> openPage(state, event.pageId)
        BottomNavEvent.GoBack -> goBack(state)
    }

    /**
     * 顺序归约一串事件：被拒绝的事件不改变状态，继续喂后续事件。
     *
     * 空序列原样返回 [initial]，便于宿主回放保存的事件日志与单测空序列边界。
     */
    fun reduceAll(
        initial: BottomNavState,
        events: List<BottomNavEvent>,
    ): BottomNavState {
        var current = initial
        for (event in events) {
            current = when (val result = reduce(current, event)) {
                is BottomNavResult.Navigated -> result.state
                is BottomNavResult.ResetToRoot -> result.state
                is BottomNavResult.Rejected -> result.stateBefore
            }
        }
        return current
    }

    /** 键名解析入口：解析失败显式拒绝，不静默回落槽位。 */
    private fun selectByKey(state: BottomNavState, tabKey: String?): BottomNavResult {
        val tab = NavTab.byKey(tabKey)
            ?: return BottomNavResult.Rejected(BottomNavRejectReason.UNKNOWN_TAB, state)
        return selectTab(state, tab)
    }

    /** 切槽主流程：同槽回栈底；异槽保留双方页栈，离开槽入历史尾部。 */
    private fun selectTab(state: BottomNavState, tab: NavTab): BottomNavResult {
        if (tab == state.currentTab) {
            return resetToRoot(state, tab)
        }
        val next = state.copy(
            currentTab = tab,
            history = state.history + state.currentTab,
        )
        return BottomNavResult.Navigated(next, next.currentTab, next.depths())
    }

    /** 重复点当前槽：清回根页并回报回退层数；已在根页时原样放行、popped 记 0。 */
    private fun resetToRoot(state: BottomNavState, tab: NavTab): BottomNavResult {
        val stack = state.stackOf(tab)
        val popped = stack.pages.size - 1
        val next = if (popped == 0) {
            state
        } else {
            state.copy(
                stacks = replaceStack(
                    state.stacks,
                    tab,
                    listOf(BottomNavState.ROOT_PAGE_ID),
                ),
            )
        }
        return BottomNavResult.ResetToRoot(next, tab, popped)
    }

    /** 槽内压子页：空白标识拒绝；达栈深上限拒绝；其余压栈尾。 */
    private fun openPage(state: BottomNavState, pageId: String): BottomNavResult {
        val trimmed = pageId.trim()
        if (trimmed.isEmpty()) {
            return BottomNavResult.Rejected(BottomNavRejectReason.BLANK_PAGE_ID, state)
        }
        val stack = state.stackOf(state.currentTab)
        if (stack.pages.size >= BottomNavState.MAX_STACK_DEPTH) {
            return BottomNavResult.Rejected(BottomNavRejectReason.STACK_OVER_LIMIT, state)
        }
        val nextPages = stack.pages + trimmed
        val next = state.copy(
            stacks = replaceStack(state.stacks, state.currentTab, nextPages),
        )
        return BottomNavResult.Navigated(next, next.currentTab, next.depths())
    }

    /** 返回键：先退当前槽页栈一层；在根页则回历史尾部相邻槽；历史空显式拒绝。 */
    private fun goBack(state: BottomNavState): BottomNavResult {
        val stack = state.stackOf(state.currentTab)
        if (stack.pages.size > 1) {
            val nextPages = stack.pages.dropLast(1)
            val next = state.copy(
                stacks = replaceStack(state.stacks, state.currentTab, nextPages),
            )
            return BottomNavResult.Navigated(next, next.currentTab, next.depths())
        }
        if (state.history.isEmpty()) {
            return BottomNavResult.Rejected(BottomNavRejectReason.BACK_STACK_EMPTY, state)
        }
        val target = state.history.last()
        val next = state.copy(
            currentTab = target,
            history = state.history.dropLast(1),
        )
        return BottomNavResult.Navigated(next, target, next.depths())
    }

    /** 替换指定槽位页栈，其余槽位与固定序原样保留（不依赖 Map / hash 序）。 */
    private fun replaceStack(
        stacks: List<NavStack>,
        tab: NavTab,
        pages: List<String>,
    ): List<NavStack> = stacks.map { current ->
        if (current.tab == tab) current.copy(pages = pages) else current
    }
}
