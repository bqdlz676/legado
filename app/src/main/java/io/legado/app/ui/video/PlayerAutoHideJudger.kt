package io.legado.app.ui.video

/**
 * 播放器控件自动隐藏计时归约器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 播放中倒计时：[PlayerAutoHideState.VisiblePlaying] 收到心跳，已过毫秒 ≥ 可见时长
 *    落 [PlayerAutoHideState.Hidden]，否则推进基线；
 *  - 暂停不隐藏：[PlayerAutoHideState.VisiblePaused] 心跳不推进、不隐藏；
 *  - 唤出重置：[PlayerAutoHideEvent.Summon] 把可见态基线重置为 0；隐藏态唤出回到
 *    播放中可见；拖拽态内唤出按「拖拽优先」不重置挂起基线；
 *  - 拖拽挂起：[PlayerAutoHideEvent.DragStart] 冻结基线进入拖拽态；[DragEnd] 按
 *    挂起基线恢复到挂起前口径；
 *  - 结束态冻结：[PlayerAutoHideEvent.Complete] 落 [PlayerAutoHideState.Ended]，
 *    此后心跳 / 唤出均不重启倒计时；
 *  - 拒绝：可见时长非正、耗时超陈旧窗口、耗时倒退 / 为负、隐藏态起拖、结束态起拖，
 *    一律返回 [PlayerAutoHideState.Rejected] 并携带原因码，状态不做静默降级；
 *  - 确定性：同输入两次归约结果逐位一致；无 IO、无 clock、无协程、无随机，入参状态不改写。
 *
 * 〔纯净度承诺〕纯 Kotlin：不接播放器实例、不碰平台类型、不读系统时钟；时间值全部由
 * 事件入参（[elapsedMs]）注入。非法迁移不抛业务异常，落拒绝态。
 */
object PlayerAutoHideJudger {

    /** 初始态：控件可见、播放中，计时从零起。 */
    fun initial(): PlayerAutoHideState = PlayerAutoHideState.VisiblePlaying(0L)

    /**
     * 纯函数归并：(当前态, 事件, 已过毫秒) → 下一态。
     *
     * 校验顺序固定：可见时长非正 → 心跳耗时负值 / 倒退 → 心跳耗时超陈旧窗口；任一前置
     * 校验失败即拒绝，不再进入迁移分支。
     *
     * @param state 当前快照
     * @param event 迁移事件
     * @param elapsedMs 距上次唤出已过毫秒（仅 [PlayerAutoHideEvent.Tick] 参与校验与推进）
     * @param hideDurationMs 可见时长（毫秒，须为正数；缺省取 [PlayerAutoHidePolicy.HIDE_DURATION_MS]）
     */
    fun reduce(
        state: PlayerAutoHideState,
        event: PlayerAutoHideEvent,
        elapsedMs: Long = 0L,
        hideDurationMs: Long = PlayerAutoHidePolicy.HIDE_DURATION_MS,
    ): PlayerAutoHideState {
        validatePolicy(hideDurationMs)?.let {
            return PlayerAutoHideState.Rejected(it)
        }
        if (event is PlayerAutoHideEvent.Tick) {
            validateElapsed(state, elapsedMs, hideDurationMs)?.let {
                return PlayerAutoHideState.Rejected(it)
            }
        }
        return when (event) {
            is PlayerAutoHideEvent.Tick -> onTick(state, elapsedMs, hideDurationMs)
            PlayerAutoHideEvent.Summon -> onSummon(state)
            PlayerAutoHideEvent.DragStart -> onDragStart(state)
            PlayerAutoHideEvent.DragEnd -> onDragEnd(state)
            PlayerAutoHideEvent.Pause -> onPause(state)
            PlayerAutoHideEvent.Resume -> onResume(state)
            PlayerAutoHideEvent.Complete -> onComplete(state)
        }
    }

    /**
     * 顺序归约一串事件：被拒绝的事件落拒绝态，继续喂后续事件；空序列原样返回 [initial]。
     * 同一 [elapsedMs] 适用于序列内全部心跳；逐帧不同耗时请逐条调用 [reduce]。
     */
    fun reduceAll(
        initial: PlayerAutoHideState,
        events: List<PlayerAutoHideEvent>,
        elapsedMs: Long = 0L,
        hideDurationMs: Long = PlayerAutoHidePolicy.HIDE_DURATION_MS,
    ): PlayerAutoHideState {
        var current = initial
        for (event in events) {
            current = reduce(current, event, elapsedMs, hideDurationMs)
        }
        return current
    }

    /** 前置校验：可见时长非正即拒绝；非正数窗口下倒计时与陈旧窗口均无定义。 */
    private fun validatePolicy(hideDurationMs: Long): PlayerAutoHideRejectReason? {
        if (hideDurationMs <= 0L) {
            return PlayerAutoHideRejectReason.NonPositiveHideDuration(
                "可见时长 $hideDurationMs ms 非正，倒计时窗口不成立",
            )
        }
        return null
    }

    /**
     * 心跳耗时校验：负值 → 非单调；新值早于已留痕基线 → 倒退；超过陈旧窗口 → 陈旧拒绝。
     * 非心跳事件不校验耗时（唤出 / 拖拽等事件不推进计时）。
     */
    private fun validateElapsed(
        state: PlayerAutoHideState,
        elapsedMs: Long,
        hideDurationMs: Long,
    ): PlayerAutoHideRejectReason? {
        if (elapsedMs < 0L) {
            return PlayerAutoHideRejectReason.NonMonotonicElapsed(
                "已过耗时 $elapsedMs ms 为负，时间轴不成立",
            )
        }
        baselineOf(state)?.let { stored ->
            if (elapsedMs < stored) {
                return PlayerAutoHideRejectReason.NonMonotonicElapsed(
                    "耗时倒退：新值 $elapsedMs ms 早于已留痕基线 $stored ms",
                )
            }
        }
        val staleBound = PlayerAutoHidePolicy.STALE_ELAPSED_MULTIPLIER * hideDurationMs
        if (elapsedMs > staleBound) {
            return PlayerAutoHideRejectReason.ElapsedBeyondStaleWindow(
                "已过耗时 $elapsedMs ms 超过陈旧窗口 $staleBound ms（${PlayerAutoHidePolicy.STALE_ELAPSED_MULTIPLIER} 倍可见时长）",
            )
        }
        return null
    }

    /** 取快照内留痕的计时基线；隐藏态 / 拒绝态无基线，不参与倒退比较。 */
    private fun baselineOf(state: PlayerAutoHideState): Long? = when (state) {
        is PlayerAutoHideState.VisiblePlaying -> state.elapsedMs
        is PlayerAutoHideState.VisiblePaused -> state.elapsedMs
        is PlayerAutoHideState.VisibleDragging -> state.frozenElapsedMs
        is PlayerAutoHideState.Ended -> state.elapsedMs
        PlayerAutoHideState.Hidden,
        is PlayerAutoHideState.Rejected -> null
    }

    /** 心跳推进：播放中归零隐藏；暂停 / 拖拽 / 隐藏 / 结束态均不推进、不隐藏。 */
    private fun onTick(
        state: PlayerAutoHideState,
        elapsedMs: Long,
        hideDurationMs: Long,
    ): PlayerAutoHideState = when (state) {
        is PlayerAutoHideState.VisiblePlaying ->
            if (elapsedMs >= hideDurationMs) {
                PlayerAutoHideState.Hidden
            } else {
                state.copy(elapsedMs = elapsedMs)
            }
        is PlayerAutoHideState.VisiblePaused -> state
        is PlayerAutoHideState.VisibleDragging -> state
        PlayerAutoHideState.Hidden -> PlayerAutoHideState.Hidden
        is PlayerAutoHideState.Ended -> state
        is PlayerAutoHideState.Rejected -> state
    }

    /** 唤出：可见态基线归零；拖拽优先不重置挂起基线；结束态不重启倒计时。 */
    private fun onSummon(state: PlayerAutoHideState): PlayerAutoHideState = when (state) {
        PlayerAutoHideState.Hidden -> PlayerAutoHideState.VisiblePlaying(0L)
        is PlayerAutoHideState.VisiblePlaying -> state.copy(elapsedMs = 0L)
        is PlayerAutoHideState.VisiblePaused -> state.copy(elapsedMs = 0L)
        is PlayerAutoHideState.VisibleDragging -> state
        is PlayerAutoHideState.Ended -> state
        is PlayerAutoHideState.Rejected -> state
    }

    /** 起拖：冻结基线进入挂起；隐藏态 / 结束态起拖拒绝；拖拽态内二次起拖幂等。 */
    private fun onDragStart(state: PlayerAutoHideState): PlayerAutoHideState = when (state) {
        is PlayerAutoHideState.VisiblePlaying ->
            PlayerAutoHideState.VisibleDragging(
                origin = PlayerAutoHideDragOrigin.PLAYING,
                frozenElapsedMs = state.elapsedMs,
            )
        is PlayerAutoHideState.VisiblePaused ->
            PlayerAutoHideState.VisibleDragging(
                origin = PlayerAutoHideDragOrigin.PAUSED,
                frozenElapsedMs = state.elapsedMs,
            )
        is PlayerAutoHideState.VisibleDragging -> state
        PlayerAutoHideState.Hidden ->
            PlayerAutoHideState.Rejected(
                PlayerAutoHideRejectReason.DragWhileHidden(
                    "控件隐藏时无可拖进度条，拒绝进入拖拽挂起态",
                ),
            )
        is PlayerAutoHideState.Ended ->
            PlayerAutoHideState.Rejected(
                PlayerAutoHideRejectReason.DragFromEnded(
                    "播放已结束，结束态不适用进度条拖拽挂起",
                ),
            )
        is PlayerAutoHideState.Rejected -> state
    }

    /** 结束拖拽：按挂起基线恢复到挂起前口径；无在拖时为确定序无操作，不判拒绝。 */
    private fun onDragEnd(state: PlayerAutoHideState): PlayerAutoHideState = when (state) {
        is PlayerAutoHideState.VisibleDragging -> when (state.origin) {
            PlayerAutoHideDragOrigin.PLAYING ->
                PlayerAutoHideState.VisiblePlaying(state.frozenElapsedMs)
            PlayerAutoHideDragOrigin.PAUSED ->
                PlayerAutoHideState.VisiblePaused(state.frozenElapsedMs)
        }
        else -> state
    }

    /** 暂停：播放中 / 拖拽中转入暂停冻结；隐藏态保持隐藏；结束态保持结束。 */
    private fun onPause(state: PlayerAutoHideState): PlayerAutoHideState = when (state) {
        is PlayerAutoHideState.VisiblePlaying ->
            PlayerAutoHideState.VisiblePaused(state.elapsedMs)
        is PlayerAutoHideState.VisiblePaused -> state
        is PlayerAutoHideState.VisibleDragging ->
            PlayerAutoHideState.VisiblePaused(state.frozenElapsedMs)
        PlayerAutoHideState.Hidden -> PlayerAutoHideState.Hidden
        is PlayerAutoHideState.Ended -> state
        is PlayerAutoHideState.Rejected -> state
    }

    /** 恢复播放：暂停态倒计时从零重启；其余口径不变。 */
    private fun onResume(state: PlayerAutoHideState): PlayerAutoHideState = when (state) {
        is PlayerAutoHideState.VisiblePaused ->
            PlayerAutoHideState.VisiblePlaying(0L)
        else -> state
    }

    /** 结束：任意可见 / 隐藏口径转入结束态冻结；已结束 / 已拒绝保持原样。 */
    private fun onComplete(state: PlayerAutoHideState): PlayerAutoHideState = when (state) {
        is PlayerAutoHideState.VisiblePlaying,
        is PlayerAutoHideState.VisiblePaused,
        is PlayerAutoHideState.VisibleDragging,
        PlayerAutoHideState.Hidden -> PlayerAutoHideState.Ended(0L)
        is PlayerAutoHideState.Ended -> state
        is PlayerAutoHideState.Rejected -> state
    }
}
