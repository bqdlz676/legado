package io.legado.app.ui.card

/**
 * WB58 · 卡片点击与长按交互归约器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 按下：坐标非法 / 时刻为负落 [CardPressState.Rejected]，拒绝前快照原样保留；
 *  - 移动：位移超 [CardPressState.SLIP_TOLERANCE_PX] 判 [CardPressState.SlipCancelled]，
 *    回位不恢复按压中；
 *  - 长按：按住时长达到 [CardPressState.LONG_PRESS_TIMEOUT_MILLIS]（含边界）落
 *    [CardPressState.LongPressTriggered]，触发后不再判点击，抬起只收口空闲；
 *  - 点击：抬起位移在容差内判 [CardPressState.TapCompleted]；与上一次点击间隔严格小于
 *    [CardPressState.DOUBLE_TAP_WINDOW_MILLIS] 判双击，双击判定后计时基准清零；
 *  - 拒绝：坐标非法 / 时长为负（含间隔为负）显式拒绝，不静默兜底；
 *  - 幂等：同输入同态归约结果一致；乱序事件不改写既有快照；时间戳由宿主注入。
 */
object CardPressMachine {

    /** 纯函数归约：[state] + [event] → 新快照；不碰平台 / 网络 / Compose，不抛业务异常。 */
    fun reduce(state: CardPressState, event: CardPressEvent): CardPressState = when (event) {
        is CardPressEvent.PressDown -> onDown(state, event)
        is CardPressEvent.Move -> onMove(state, event)
        is CardPressEvent.PressUp -> onUp(state, event)
        is CardPressEvent.Tick -> onTick(state, event)
    }

    /**
     * 顺序归约一串事件：被拒绝的事件按规则落拒绝态并保留前快照，继续喂后续事件；
     * 空序列原样返回 [initial]，便于宿主回放事件日志与单测空序列边界。
     */
    fun reduceAll(initial: CardPressState, events: List<CardPressEvent>): CardPressState {
        var current = initial
        for (event in events) {
            current = reduce(current, event)
        }
        return current
    }

    /** 按下主流程：校验 → 在途按压乱序不改写 → 落按压中，并继承上次点击时刻作双击基准。 */
    private fun onDown(state: CardPressState, event: CardPressEvent.PressDown): CardPressState {
        validate(event.point, event.now, state)?.let { return it }
        val base = unwrap(state)
        return when (base) {
            is CardPressState.Pressing,
            is CardPressState.LongPressTriggered,
            is CardPressState.SlipCancelled -> state
            else -> CardPressState.Pressing(
                track = PressTrack(pressedAtMillis = event.now, origin = event.point, current = event.point),
                lastTapAtMillis = lastTapAtMillis(state),
            )
        }
    }

    /** 移动主流程：校验 → 按压中更新轨迹，超容差取消；其余态乱序不改写。 */
    private fun onMove(state: CardPressState, event: CardPressEvent.Move): CardPressState {
        validate(event.point, event.now, state)?.let { return it }
        val base = unwrap(state)
        return when (base) {
            is CardPressState.Pressing -> {
                val track = base.track.copy(current = event.point)
                if (track.movedDistance > CardPressState.SLIP_TOLERANCE_PX) {
                    CardPressState.SlipCancelled(track = track, movedDistance = track.movedDistance)
                } else {
                    base.copy(track = track)
                }
            }
            else -> state
        }
    }

    /** 抬起主流程：按压中判点击 / 滑出；长按触发后抬起只收口空闲，不重复触发点击。 */
    private fun onUp(state: CardPressState, event: CardPressEvent.PressUp): CardPressState {
        validate(event.point, event.now, state)?.let { return it }
        val base = unwrap(state)
        return when (base) {
            is CardPressState.Pressing -> {
                val track = base.track.copy(current = event.point)
                val elapsed = event.now - track.pressedAtMillis
                if (elapsed < 0) {
                    return CardPressState.Rejected(PressRejectReason.NEGATIVE_DURATION, base)
                }
                if (track.movedDistance > CardPressState.SLIP_TOLERANCE_PX) {
                    return CardPressState.SlipCancelled(track = track, movedDistance = track.movedDistance)
                }
                val lastTapAt = base.lastTapAtMillis
                val isDoubleTap = lastTapAt > 0 &&
                    event.now - lastTapAt < CardPressState.DOUBLE_TAP_WINDOW_MILLIS
                CardPressState.TapCompleted(
                    track = track,
                    completedAtMillis = event.now,
                    isDoubleTap = isDoubleTap,
                )
            }
            is CardPressState.LongPressTriggered,
            is CardPressState.SlipCancelled -> CardPressState.Idle(lastTapAtMillis = 0L)
            else -> state
        }
    }

    /** 时钟复核：按压中达到长按阈值触发长按；未达保持按压中；间隔为负显式拒绝。 */
    private fun onTick(state: CardPressState, event: CardPressEvent.Tick): CardPressState {
        if (event.now < 0) {
            return CardPressState.Rejected(PressRejectReason.NEGATIVE_DURATION, unwrap(state))
        }
        val base = unwrap(state)
        return when (base) {
            is CardPressState.Pressing -> {
                val elapsed = event.now - base.track.pressedAtMillis
                when {
                    elapsed < 0 -> CardPressState.Rejected(PressRejectReason.NEGATIVE_DURATION, base)
                    elapsed >= CardPressState.LONG_PRESS_TIMEOUT_MILLIS ->
                        CardPressState.LongPressTriggered(track = base.track, heldMillis = elapsed)
                    else -> state
                }
            }
            else -> state
        }
    }

    /** 输入校验：时刻为负先判时长非法，再判坐标非法；通过返回 null。 */
    private fun validate(
        point: PressPoint,
        now: Long,
        state: CardPressState,
    ): CardPressState.Rejected? {
        val base = unwrap(state)
        if (now < 0) return CardPressState.Rejected(PressRejectReason.NEGATIVE_DURATION, base)
        if (!point.isValid) return CardPressState.Rejected(PressRejectReason.ILLEGAL_COORDINATE, base)
        return null
    }

    /** 取拒绝前快照：拒绝态回退到 stateBefore 继续归约，其余态原样返回。 */
    private fun unwrap(state: CardPressState): CardPressState =
        if (state is CardPressState.Rejected) state.stateBefore else state

    /**
     * 双击计时基准：空闲取自带时刻；单击完成取完成时刻，双击完成已清零；
     * 拒绝态回退到拒绝前快照再取；按压中 / 长按 / 取消态无可比对点击，基准为 0。
     */
    private fun lastTapAtMillis(state: CardPressState): Long = when (state) {
        is CardPressState.Idle -> state.lastTapAtMillis
        is CardPressState.Pressing -> state.lastTapAtMillis
        is CardPressState.TapCompleted -> if (state.isDoubleTap) 0L else state.completedAtMillis
        is CardPressState.Rejected -> lastTapAtMillis(state.stateBefore)
        else -> 0L
    }
}
