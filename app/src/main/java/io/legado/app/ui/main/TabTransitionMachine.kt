package io.legado.app.ui.main

/**
 * Tab 切换方向与动效档位归约器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 方向：目标序小于当前序判 [TransitionDirection.RIGHT]，大于判 [LEFT]，相等不起动画；
 *  - 同槽位请求落 [TabTransitionState.SameTabIgnored]，不动画、不改槽位；
 *  - 去抖：距最近一次可接受切换不足 [TabTransitionState.DEBOUNCE_WINDOW_MILLIS]
 *    （严格小于窗口，临界相等放行）的第二次点击落 [TabTransitionState.DebounceSuppressed]，
 *    被抑制目标留痕，窗口过期后下一次合法点击正常切换；
 *  - 动画未完成时新请求同样按去抖规则处理：窗口内抑制，窗口外允许打断在途动画进入新切换；
 *  - 切换落地事件把 [TabTransitionState.Switching] 收口回 [TabTransitionState.Idle]；
 *  - 非法槽位 / 非法档位一律 [TabTransitionState.Rejected]，状态不做静默降级；
 *  - 同输入同态归约结果一致（幂等），时间戳由宿主注入，本件不取系统时钟。
 *
 * 时长锚点：短 120ms / 中 200ms 取自 docs/落文-规格切片/切片-15-全局动效铁律.md:7
 * （点触反馈 120ms、遮罩淡入淡出 200ms）；长 280ms 规格无 Tab 切换条目，兜底取
 * Sheet 弹起 250ms 与卡片浮入 350ms 之间；去抖 250ms 同为兜底量级，理由见
 * [TabTransitionState.DEBOUNCE_WINDOW_MILLIS] KDoc。
 */
object TabTransitionMachine {

    /**
     * 纯函数归约：[state] + [event] → 新快照；不碰平台 / 网络 / Compose，不抛业务异常。
     */
    fun reduce(state: TabTransitionState, event: TabTransitionEvent): TabTransitionState =
        when (event) {
            is TabTransitionEvent.SelectByKey -> reduceByKey(state, event)
            is TabTransitionEvent.SelectTab -> selectTab(state, event)
            TabTransitionEvent.SwitchFinished -> finish(state)
        }

    /**
     * 顺序归约一串事件：被拒绝 / 被抑制的事件按规则落对应态，继续喂后续事件。
     *
     * 空序列原样返回 [initial]，便于宿主回放保存的事件日志与单测空序列边界。
     */
    fun reduceAll(
        initial: TabTransitionState,
        events: List<TabTransitionEvent>,
    ): TabTransitionState {
        var current = initial
        for (event in events) {
            current = reduce(current, event)
        }
        return current
    }

    /** 键名解析入口：槽位先解析，再解析档位；任一失败显式拒绝，不静默兜底。 */
    private fun reduceByKey(
        state: TabTransitionState,
        event: TabTransitionEvent.SelectByKey,
    ): TabTransitionState {
        val tab = NavTab.byKey(event.tabKey)
            ?: return TabTransitionState.Rejected(TransitionRejectReason.ILLEGAL_TAB, state)
        val tier = TransitionTier.byKey(event.tierKey)
            ?: return TabTransitionState.Rejected(TransitionRejectReason.ILLEGAL_TIER, state)
        return selectTab(state, TabTransitionEvent.SelectTab(tab, tier, event.now))
    }

    /** 槽位请求主流程：同槽忽略 → 去抖判定 → 方向判定 → 进入切换中。 */
    private fun selectTab(
        state: TabTransitionState,
        event: TabTransitionEvent.SelectTab,
    ): TabTransitionState {
        val holder = currentTab(state)

        if (event.tab == holder) {
            // 幂等：已在目标槽位，不起动画、不改槽位。
            return TabTransitionState.SameTabIgnored(event.tab, event.now)
        }

        val lastAcceptedAt = acceptedAtMillis(state)
        val elapsed = event.now - lastAcceptedAt
        if (lastAcceptedAt != 0L && elapsed < TabTransitionState.DEBOUNCE_WINDOW_MILLIS) {
            // 去抖窗口内（含时钟回拨导致的负间隔）：抑制本次点击，目标留痕不吞结果。
            return TabTransitionState.DebounceSuppressed(
                current = holder,
                suppressedTarget = event.tab,
                suppressedAtMillis = event.now,
                lastAcceptedAtMillis = lastAcceptedAt,
            )
        }

        val direction = directionOf(from = holder, target = event.tab)
        return TabTransitionState.Switching(
            from = holder,
            target = event.tab,
            direction = direction,
            tier = event.tier,
            startedAtMillis = event.now,
        )
    }

    /** 落地确认：切换中收口回静止在目标槽位；其余态幂等放行。 */
    private fun finish(state: TabTransitionState): TabTransitionState = when (state) {
        is TabTransitionState.Switching -> TabTransitionState.Idle(state.target)
        else -> state
    }

    /**
     * 取当前可见槽位：静止 / 同槽忽略 / 抑制态各持可见槽位；切换中可见发起前槽位；
     * 拒绝态回退到拒绝前快照再取。
     */
    private fun currentTab(state: TabTransitionState): NavTab = when (state) {
        is TabTransitionState.Idle -> state.current
        is TabTransitionState.Switching -> state.from
        is TabTransitionState.SameTabIgnored -> state.attempted
        is TabTransitionState.DebounceSuppressed -> state.current
        is TabTransitionState.Rejected -> currentTab(state.stateBefore)
    }

    /**
     * 去抖计时基准：最近一次进入切换中的时刻；抑制态沿用该基准继续计时；
     * 静止 / 忽略态基准为 0，表示没有在途或最近一次可接受切换，下一次点击不受去抖限制；
     * 拒绝态回退到拒绝前快照再取基准。
     */
    private fun acceptedAtMillis(state: TabTransitionState): Long = when (state) {
        is TabTransitionState.Switching -> state.startedAtMillis
        is TabTransitionState.DebounceSuppressed -> state.lastAcceptedAtMillis
        is TabTransitionState.Rejected -> acceptedAtMillis(state.stateBefore)
        else -> 0L
    }

    /** 方向判定：按 P-11 固定顺序比较槽位序；相等已在主流程拦截，这里不会返回 NONE。 */
    private fun directionOf(from: NavTab, target: NavTab): TransitionDirection {
        val order = NavTab.defaultOrder
        val fromIndex = order.indexOf(from)
        val targetIndex = order.indexOf(target)
        return when {
            targetIndex < fromIndex -> TransitionDirection.RIGHT
            targetIndex > fromIndex -> TransitionDirection.LEFT
            else -> TransitionDirection.NONE
        }
    }
}
