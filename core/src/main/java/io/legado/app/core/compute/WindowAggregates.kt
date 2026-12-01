package io.legado.app.core.compute

/**
 * 去抖 / 节流窗口（纯函数 reducer，零线程、零 sleep、零直读时钟）。
 *
 * 为什么归 core：窗口是否放行一次事件，是「上一次时刻 + 当前时刻 + 窗口长度」的纯判定，
 * 可在纯 JVM 下单测；当前时刻由调用方以参数 [now] 传入（生产侧接 `ClockPort`，测试侧固定值），
 * 本件不起定时器、不挂回调、不持有全局状态。
 *
 * 〔状态口径〕窗口状态是不可变数据类；每次判定返回 [XxxDecision]（是否放行 + 下一状态），
 * 调用方用下一状态替换旧快照，不就地改字段。
 */
object WindowAggregates

/**
 * 去抖（debounce）trailing 口径：事件连续到达时不断重置计时器，静默满 [delayMs] 后才发出
 * 最后一次事件；窗口期内的中间事件不逐个发出。
 */
object DebounceWindow {

    /**
     * 新事件到达：重置计时器为本事件时刻，本轮不立即发出（trailing 由 [evaluate] 收口）。
     *
     * @param prev 上一帧窗口状态；[DebounceState.idle] 为首帧。
     * @param now 本事件时刻（epoch 毫秒，调用方注入）。
     * @param key 事件去重键（透传，供调用方识别 trailing 归属于哪次事件）。
     */
    fun accept(prev: DebounceState, now: Long, key: String): DebounceDecision =
        DebounceDecision(shouldEmit = false, state = DebounceState(lastEventAt = now, pendingKey = key))

    /**
     * 节拍推进：有待发事件且距最近一次事件已满 [delayMs] → 发出 trailing 并清空待发；
     * 否则原样保留状态。
     *
     * @param prev 上一帧窗口状态。
     * @param now 推进时刻（epoch 毫秒，调用方注入）。
     * @param delayMs 去抖窗口（毫秒）；负值按 0 兜底（满 0 毫秒即放行）。
     */
    fun evaluate(prev: DebounceState, now: Long, delayMs: Long): DebounceDecision {
        if (prev.pendingKey == null) return DebounceDecision(shouldEmit = false, state = prev)
        val delay = delayMs.coerceAtLeast(0L)
        return if (now - prev.lastEventAt >= delay) {
            DebounceDecision(shouldEmit = true, state = DebounceState(0L, null))
        } else {
            DebounceDecision(shouldEmit = false, state = prev)
        }
    }
}

/**
 * 节流（throttle）口径：距上次发出未满 [intervalMs] 的事件一律压住；满间隔后下一次事件立即发出。
 * 与去抖不同：节流在窗口内保留首次放行，不 trailing 收口末次。
 */
object ThrottleWindow {

    /**
     * 判定一次事件是否放行。
     *
     * @param prev 上一帧窗口状态；[ThrottleState.idle] 为首帧（首事件必放行）。
     * @param now 本事件时刻（epoch 毫秒，调用方注入）。
     * @param key 事件键（透传到下一状态，供调用方识别被压住的事件）。
     * @param intervalMs 节流间隔（毫秒）；负值按 0 兜底。
     */
    fun accept(prev: ThrottleState, now: Long, key: String, intervalMs: Long): ThrottleDecision {
        val interval = intervalMs.coerceAtLeast(0L)
        val last = prev.lastEmittedAt
        return if (last == null || now - last >= interval) {
            ThrottleDecision(shouldEmit = true, state = ThrottleState(lastEmittedAt = now, pendingKey = key))
        } else {
            // 时钟回拨（now < last）时差为负，必然小于间隔，压住不发；保留上次发出时刻不回退。
            ThrottleDecision(shouldEmit = false, state = ThrottleState(lastEmittedAt = last, pendingKey = key))
        }
    }
}

/** 去抖状态（不可变）；[pendingKey] 为待 trailing 的事件键，null = 无待发。 */
data class DebounceState(
    val lastEventAt: Long,
    val pendingKey: String?,
) {
    companion object {
        /** 首帧：无事件、无待发。 */
        fun idle(): DebounceState = DebounceState(0L, null)
    }
}

/** 去抖判定结果：[shouldEmit] 为本轮是否发出 trailing，[state] 为下一帧状态。 */
data class DebounceDecision(
    val shouldEmit: Boolean,
    val state: DebounceState,
)

/** 节流状态（不可变）；[lastEmittedAt] 为上次发出时刻，null = 尚未发出过。 */
data class ThrottleState(
    val lastEmittedAt: Long?,
    val pendingKey: String?,
) {
    companion object {
        /** 首帧：未发出过任何事件。 */
        fun idle(): ThrottleState = ThrottleState(null, null)
    }
}

/** 节流判定结果：[shouldEmit] 为本轮是否放行，[state] 为下一帧状态。 */
data class ThrottleDecision(
    val shouldEmit: Boolean,
    val state: ThrottleState,
)
