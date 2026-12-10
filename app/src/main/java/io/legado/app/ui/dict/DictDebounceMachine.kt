package io.legado.app.ui.dict

/**
 * 查词输入防抖窗口与连续输入合并判定归约器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 窗口内合并：[DictDebounceEvent.Type] 非空文本在等待中到达，覆盖待触发文本、合并计数
 *    加 1、窗口基线归零重计；空闲 / 收口态上的首条输入新开窗口；
 *  - 到期触发：[DictDebounceEvent.Tick] 推进已过毫秒，`elapsedMs >= 窗口时长` 落
 *    [DictDebounceState.Fired]（闭区间，恰好到期算触发）；未到期回写基线；
 *  - 提交优先：等待中收到 [DictDebounceEvent.Submit] 立即落 [DictDebounceState.Submitted]，
 *    取消窗口等待；已收口态上的提交不二次触发，无待办提交落拒绝态；
 *  - 同帧确定序：提交与到期同帧时按事件到达顺序逐条归约——先到期后提交，提交在 [Fired]
 *    上幂等不重发；先提交后到期，心跳在 [Submitted] 上不重发；不存在「一帧双触发」；
 *  - 拒绝：窗口时长非正、耗时为负 / 倒退、空输入、无待办提交，一律返回
 *    [DictDebounceState.Rejected] 并携带原因码与拒绝前快照，不静默降级；
 *  - 确定性：同输入两次归约结果逐字段一致；无 IO、无 clock、无协程、无随机，入参状态不改写。
 *
 * 〔纯净度承诺〕纯 Kotlin：不接输入框 / ViewModel 实例、不碰平台类型、不读系统时钟；
 * 时间值全部由事件入参（[elapsedMs]）注入。非法迁移不抛业务异常，落拒绝态。
 */
object DictDebounceMachine {

    /** 初始态：空闲，无待触发文本。 */
    fun initial(): DictDebounceState = DictDebounceState.Idle

    /**
     * 纯函数归并：(当前态, 事件, 已过毫秒) → 下一态。
     *
     * 校验顺序固定：窗口时长非正 → 心跳耗时负值 / 倒退；任一前置校验失败即拒绝，不再进入
     * 迁移分支。非心跳事件不校验耗时（输入 / 提交不推进计时）。
     *
     * @param state 当前快照
     * @param event 迁移事件（输入 / 心跳 / 提交）
     * @param elapsedMs 距最近一次输入已过毫秒（仅 [DictDebounceEvent.Tick] 参与校验与推进）
     * @param windowMs 防抖窗口时长（毫秒，须为正数；缺省取 [DictDebouncePolicy.WINDOW_MS]）
     */
    fun reduce(
        state: DictDebounceState,
        event: DictDebounceEvent,
        elapsedMs: Long = 0L,
        windowMs: Long = DictDebouncePolicy.WINDOW_MS,
    ): DictDebounceState {
        validateWindow(windowMs)?.let {
            return DictDebounceState.Rejected(it, state)
        }
        if (event is DictDebounceEvent.Tick) {
            validateElapsed(state, elapsedMs)?.let {
                return DictDebounceState.Rejected(it, state)
            }
        }
        return when (event) {
            is DictDebounceEvent.Type -> onType(state, event.text)
            DictDebounceEvent.Tick -> onTick(state, elapsedMs, windowMs)
            DictDebounceEvent.Submit -> onSubmit(state)
        }
    }

    /**
     * 顺序归约一串事件：被拒绝的事件落拒绝态，继续喂后续事件；空序列原样返回 [initial]。
     * 同一 [elapsedMs] 适用于序列内全部心跳；逐帧不同耗时请逐条调用 [reduce]。
     */
    fun reduceAll(
        initial: DictDebounceState,
        events: List<DictDebounceEvent>,
        elapsedMs: Long = 0L,
        windowMs: Long = DictDebouncePolicy.WINDOW_MS,
    ): DictDebounceState {
        var current = initial
        for (event in events) {
            current = reduce(current, event, elapsedMs, windowMs)
        }
        return current
    }

    /** 前置校验：窗口时长非正即拒绝；零宽 / 负宽窗口下等待与到期判定均无定义。 */
    private fun validateWindow(windowMs: Long): DictDebounceRejectReason? {
        if (windowMs <= 0L) {
            return DictDebounceRejectReason.NonPositiveWindow(
                "防抖窗口 $windowMs ms 非正，等待窗口不成立",
            )
        }
        return null
    }

    /**
     * 心跳耗时校验：负值 → 时间轴不成立；新值早于等待态已留痕基线 → 倒退。
     * 非等待态无基线留痕，不参与倒退比较；非心跳事件不校验耗时。
     */
    private fun validateElapsed(
        state: DictDebounceState,
        elapsedMs: Long,
    ): DictDebounceRejectReason? {
        if (elapsedMs < 0L) {
            return DictDebounceRejectReason.NegativeElapsed(
                "已过耗时 $elapsedMs ms 为负，时间轴不成立",
            )
        }
        if (state is DictDebounceState.Waiting && elapsedMs < state.elapsedMs) {
            return DictDebounceRejectReason.ElapsedRegressed(
                "耗时倒退：新值 $elapsedMs ms 早于已留痕基线 ${state.elapsedMs} ms",
            )
        }
        return null
    }

    /** 输入分支：空文本拒绝；非空文本新开窗口或并入当前窗口，收口态上的新输入另起一轮。 */
    private fun onType(state: DictDebounceState, text: String): DictDebounceState {
        if (isBlank(text)) {
            return DictDebounceState.Rejected(
                DictDebounceRejectReason.BlankInput(
                    "输入为空白，不并入待触发文本",
                ),
                state,
            )
        }
        return when (state) {
            is DictDebounceState.Waiting ->
                state.copy(text = text, mergedCount = state.mergedCount + 1, elapsedMs = 0L)
            is DictDebounceState.Idle,
            is DictDebounceState.Fired,
            is DictDebounceState.Submitted ->
                DictDebounceState.Waiting(text = text, mergedCount = 1, elapsedMs = 0L)
            is DictDebounceState.Rejected -> state
        }
    }

    /** 心跳分支：等待中满窗口落到期触发；未到期回写基线；其余态幂等保持。 */
    private fun onTick(
        state: DictDebounceState,
        elapsedMs: Long,
        windowMs: Long,
    ): DictDebounceState = when (state) {
        is DictDebounceState.Waiting ->
            if (elapsedMs >= windowMs) {
                DictDebounceState.Fired(text = state.text, mergedCount = state.mergedCount)
            } else {
                state.copy(elapsedMs = elapsedMs)
            }
        is DictDebounceState.Idle,
        is DictDebounceState.Fired,
        is DictDebounceState.Submitted,
        is DictDebounceState.Rejected -> state
    }

    /** 提交分支：等待中立即触发并取消等待；已收口态幂等；无待办提交拒绝。 */
    private fun onSubmit(state: DictDebounceState): DictDebounceState = when (state) {
        is DictDebounceState.Waiting -> DictDebounceState.Submitted(state.text)
        is DictDebounceState.Fired,
        is DictDebounceState.Submitted -> state
        is DictDebounceState.Idle ->
            DictDebounceState.Rejected(
                DictDebounceRejectReason.SubmitWithoutPending(
                    "空闲态无待提交文本，本次提交拒绝",
                ),
                state,
            )
        is DictDebounceState.Rejected -> state
    }

    /** 空白判定：空串 / 仅半角空格 / 仅全角空格及其他 Unicode 空白，归一后无有效字符。 */
    private fun isBlank(text: String): Boolean = text.trim().isEmpty()
}
