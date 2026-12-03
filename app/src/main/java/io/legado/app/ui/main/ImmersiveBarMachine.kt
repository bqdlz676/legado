package io.legado.app.ui.main

/**
 * WB159 · 阅读页顶部栏 / 状态栏显隐三档归约机（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 切档：枚举 / 键名解析到在册三档后落地，结果回报切换前的前一档；
 *  - 自动隐藏阈值：切 [ImmersiveBarMode.AUTO_HIDE] 必须同时给延迟毫秒与触发位移；
 *    任一为空落 [ImmersiveBarRejectReason.AUTO_HIDE_MISSING_THRESHOLD]，任一非正落
 *    [ImmersiveBarRejectReason.THRESHOLD_NON_POSITIVE]；
 *  - 互斥冲突：同刻请求常显与常隐落
 *    [ImmersiveBarRejectReason.VISIBLE_HIDDEN_CONFLICT]，状态不落地；
 *  - 未知档：null 枚举 / 未知键名 / 并置请求两标志皆假，落
 *    [ImmersiveBarRejectReason.UNKNOWN_MODE]；
 *  - 退出沉浸：[ImmersiveBarEvent.RestorePrevious] 回到记忆的前一档并清空记忆；
 *    无前档落 [ImmersiveBarRejectReason.RESTORE_NO_PREVIOUS]；
 *  - 同档重复切：幂等放行，快照原样保留，已切换结果的前一档即当前档；
 *  - 记忆规则：首次由常显进入沉浸档时记下常显档；沉浸档之间互切不覆盖记忆；显式切回
 *    常显清空记忆；恢复后记忆清空；
 *  - 幂等确定：同输入同态归约结果逐字段一致；三档按 [ImmersiveBarMode.defaultOrder]
 *    固定序，结果不依赖集合遍历序与 hash 序。
 *
 * 分域：本件只管显隐三档互斥与切换；动效时长 / 曲线归 MotionSpec，底部导航归
 * [BottomNavMachine]，网格分域归 [GridColumnResolver]。
 */
object ImmersiveBarMachine {

    /**
     * 纯函数归约：[state] + [event] → 结果；不碰平台 / 网络 / Compose，不取系统时钟，
     * 不抛业务异常。
     */
    fun reduce(state: ImmersiveBarState, event: ImmersiveBarEvent): ImmersiveBarResult = when (event) {
        is ImmersiveBarEvent.SelectMode -> select(
            state = state,
            target = event.mode,
            autoHideDelayMillis = event.autoHideDelayMillis,
            scrollTriggerOffsetPx = event.scrollTriggerOffsetPx,
        )
        is ImmersiveBarEvent.SelectByKey -> select(
            state = state,
            target = ImmersiveBarMode.byKey(event.modeKey),
            autoHideDelayMillis = event.autoHideDelayMillis,
            scrollTriggerOffsetPx = event.scrollTriggerOffsetPx,
        )
        is ImmersiveBarEvent.RequestExclusivePair -> exclusivePair(state, event)
        ImmersiveBarEvent.RestorePrevious -> restore(state)
    }

    /**
     * 顺序归约一串事件：被拒绝的事件不改变状态，继续喂后续事件。
     *
     * 空序列原样返回 [initial]，便于宿主回放保存的事件日志与单测空序列边界。
     */
    fun reduceAll(
        initial: ImmersiveBarState,
        events: List<ImmersiveBarEvent>,
    ): ImmersiveBarState {
        var current = initial
        for (event in events) {
            current = when (val result = reduce(current, event)) {
                is ImmersiveBarResult.Switched -> result.state
                is ImmersiveBarResult.Restored -> result.state
                is ImmersiveBarResult.Rejected -> result.stateBefore
            }
        }
        return current
    }

    /** 并置请求：常显常隐同刻皆真为互斥冲突；皆假为无档可落；否则按单档走切档主流程。 */
    private fun exclusivePair(
        state: ImmersiveBarState,
        event: ImmersiveBarEvent.RequestExclusivePair,
    ): ImmersiveBarResult {
        if (event.wantAlwaysVisible && event.wantAlwaysHidden) {
            return ImmersiveBarResult.Rejected(
                ImmersiveBarRejectReason.VISIBLE_HIDDEN_CONFLICT,
                state,
            )
        }
        val target = when {
            event.wantAlwaysVisible -> ImmersiveBarMode.ALWAYS_VISIBLE
            event.wantAlwaysHidden -> ImmersiveBarMode.ALWAYS_HIDDEN
            else -> null
        }
        return select(state, target, delay = null, offset = null)
    }

    /** 切档主流程：档解析 → 同档幂等 → 阈值校验 → 落地并更新记忆与阈值。 */
    private fun select(
        state: ImmersiveBarState,
        target: ImmersiveBarMode?,
        delay: Long?,
        offset: Int?,
    ): ImmersiveBarResult {
        val mode = target ?: return ImmersiveBarResult.Rejected(
            ImmersiveBarRejectReason.UNKNOWN_MODE,
            state,
        )

        if (mode == state.current) {
            // 同档重复切幂等：快照原样保留；已切换结果仍回报当前档为前一档。
            return ImmersiveBarResult.Switched(state, state.current, state.current)
        }

        if (mode == ImmersiveBarMode.AUTO_HIDE) {
            if (delay == null || offset == null) {
                return ImmersiveBarResult.Rejected(
                    ImmersiveBarRejectReason.AUTO_HIDE_MISSING_THRESHOLD,
                    state,
                )
            }
            if (delay <= 0 || offset <= 0) {
                return ImmersiveBarResult.Rejected(
                    ImmersiveBarRejectReason.THRESHOLD_NON_POSITIVE,
                    state,
                )
            }
        }

        val rememberedNext = when {
            // 显式切回常显：沉浸结束，清空此前记忆。
            mode == ImmersiveBarMode.ALWAYS_VISIBLE -> null
            // 首次由非沉浸档进入沉浸档：记忆进入前的档；沉浸档之间互切不覆盖记忆。
            state.remembered == null && !state.current.isImmersive && mode.isImmersive ->
                state.current
            else -> state.remembered
        }

        val next = state.copy(
            current = mode,
            remembered = rememberedNext,
            autoHideDelayMillis = if (mode == ImmersiveBarMode.AUTO_HIDE) delay else null,
            scrollTriggerOffsetPx = if (mode == ImmersiveBarMode.AUTO_HIDE) offset else null,
        )
        return ImmersiveBarResult.Switched(next, mode, state.current)
    }

    /** 退出沉浸：回到记忆的前一档并清空记忆与阈值；无前档显式拒绝。 */
    private fun restore(state: ImmersiveBarState): ImmersiveBarResult {
        val previous = state.remembered ?: return ImmersiveBarResult.Rejected(
            ImmersiveBarRejectReason.RESTORE_NO_PREVIOUS,
            state,
        )
        val next = state.copy(
            current = previous,
            remembered = null,
            autoHideDelayMillis = null,
            scrollTriggerOffsetPx = null,
        )
        return ImmersiveBarResult.Restored(next, previous)
    }
}
