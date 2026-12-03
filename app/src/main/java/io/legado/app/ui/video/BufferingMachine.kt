package io.legado.app.ui.video

/**
 * 播放缓冲水位与卡顿提示的纯函数归约器（不接播放器实例、不碰 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕所有「当前态 × 水位快照 → 播放中 / 缓冲转圈 / 弱网卡顿提示 / 拒绝」
 * 的裁决收口在 [start] / [reduce]：剩余水位低于起缓阈值进缓冲中、缓冲中恢复超过阈值
 * 回到播放中、同一位置停留超过卡顿阈值升级弱网提示、位置前进或水位恢复后自动收起、
 * 时长非正 / 位置越界 / 时刻倒退一律拒绝带原因。接线层只翻译事件与执行结果，不得自改状态。
 *
 * 〔纯净度承诺〕纯函数簇：无 IO、无随机、无可变全局；同一 `(state, event)` 多次归约
 * 必得同一结果，分支只按事件入参与状态字段顺序裁决，不依赖 hash 序。时间值由事件
 * 入参注入，本件不读系统时钟。非法输入不抛异常，返回 [BufferingState.Rejected]
 * 且状态不推进。
 */
object BufferingMachine {

    /**
     * 首帧入口：无前态快照只按水位裁决，不判卡顿（无停留历史可累计）。
     * 非法快照同样返回 [BufferingState.Rejected]，不抛异常。
     */
    fun start(event: BufferingEvent.Snapshot): BufferingState = advance(previous = null, event = event)

    /**
     * 纯函数归并：[previous] 当前态 + [event] 水位快照 → 下一态。
     * 同一时刻的重复快照幂等返回原态；时刻倒退、时长非正、位置越界返回拒绝态。
     */
    fun reduce(previous: BufferingState, event: BufferingEvent.Snapshot): BufferingState =
        advance(previous = previous, event = event)

    /** 统一归约入口：校验 → 幂等 → 倒退拦截 → 按当前态分支裁决。 */
    private fun advance(
        previous: BufferingState?,
        event: BufferingEvent.Snapshot,
    ): BufferingState {
        validate(event)?.let { return it }

        // 同一时刻重复事件幂等：快照时刻与上次被采纳时刻相等，状态原样不动。
        if (previous != null && event.tickAtSeconds == previous.lastTickAtSeconds) {
            return previous
        }

        // 时刻倒退拦截：注入时钟值必须单调不减；倒退即拒绝，不继承任何位置锚点。
        if (previous != null && event.tickAtSeconds < previous.lastTickAtSeconds) {
            return BufferingState.Rejected(
                reason = BufferingRejectReason.TickRewound(
                    previousTickAtSeconds = previous.lastTickAtSeconds,
                    currentTickAtSeconds = event.tickAtSeconds,
                ),
                lastTickAtSeconds = event.tickAtSeconds,
            )
        }

        val remaining = (event.bufferedSeconds - event.positionSeconds).coerceAtLeast(0.0)

        return when (previous) {
            // 首帧与拒绝态之后：无可继承位置锚点，按水位直接裁决，不累计卡顿。
            null,
            is BufferingState.Rejected -> byWaterLevel(remaining, event)

            is BufferingState.Playing -> fromPlaying(previous, remaining, event)
            is BufferingState.Buffering -> fromBuffering(previous, remaining, event)
            is BufferingState.StallPrompt -> fromStallPrompt(previous, remaining, event)
        }
    }

    /**
     * 合法性校验：时长非正 → 拒绝；位置 < 0 或 > 时长 → 拒绝。
     * 通过返回 null，不通过返回带原因的拒绝态。
     */
    private fun validate(event: BufferingEvent.Snapshot): BufferingState.Rejected? {
        if (event.durationSeconds <= 0.0) {
            return BufferingState.Rejected(
                reason = BufferingRejectReason.DurationNonPositive(event.durationSeconds),
                lastTickAtSeconds = event.tickAtSeconds,
            )
        }
        if (event.positionSeconds < 0.0 || event.positionSeconds > event.durationSeconds) {
            return BufferingState.Rejected(
                reason = BufferingRejectReason.PositionOutOfBounds(
                    positionSeconds = event.positionSeconds,
                    durationSeconds = event.durationSeconds,
                ),
                lastTickAtSeconds = event.tickAtSeconds,
            )
        }
        return null
    }

    /** 首帧 / 恢复后的水位裁决：低于起缓阈值落缓冲中，否则落播放中。 */
    private fun byWaterLevel(
        remaining: Double,
        event: BufferingEvent.Snapshot,
    ): BufferingState = if (remaining < BufferingPolicy.MIN_REMAINING_BUFFER_SECONDS) {
        BufferingState.Buffering(
            bufferedSeconds = event.bufferedSeconds,
            positionSeconds = event.positionSeconds,
            lastTickAtSeconds = event.tickAtSeconds,
        )
    } else {
        BufferingState.Playing(
            remainingBufferSeconds = remaining,
            positionSeconds = event.positionSeconds,
            lastTickAtSeconds = event.tickAtSeconds,
        )
    }

    /** 播放中分支：先判停留升级卡顿，再按水位迁移；等于阈值滞回保持播放中。 */
    private fun fromPlaying(
        previous: BufferingState.Playing,
        remaining: Double,
        event: BufferingEvent.Snapshot,
    ): BufferingState {
        val dwell = dwellSeconds(previous.positionSeconds, previous.lastTickAtSeconds, event)
        if (dwell > BufferingPolicy.STALL_PROMPT_SECONDS) {
            return stallPrompt(previous.positionSeconds, dwell, previous.lastTickAtSeconds, event)
        }
        return when {
            remaining < BufferingPolicy.MIN_REMAINING_BUFFER_SECONDS ->
                BufferingState.Buffering(
                    bufferedSeconds = event.bufferedSeconds,
                    positionSeconds = event.positionSeconds,
                    lastTickAtSeconds = event.tickAtSeconds,
                )

            remaining > BufferingPolicy.MIN_REMAINING_BUFFER_SECONDS ->
                BufferingState.Playing(
                    remainingBufferSeconds = remaining,
                    positionSeconds = event.positionSeconds,
                    lastTickAtSeconds = event.tickAtSeconds,
                )

            // 等于阈值：滞回不切换，只推进锚点时刻，避免边界来回抖动。
            else -> previous.copy(
                remainingBufferSeconds = remaining,
                positionSeconds = event.positionSeconds,
                lastTickAtSeconds = event.tickAtSeconds,
            )
        }
    }

    /** 缓冲中分支：先判停留升级卡顿，再按水位恢复；等于阈值滞回保持缓冲中。 */
    private fun fromBuffering(
        previous: BufferingState.Buffering,
        remaining: Double,
        event: BufferingEvent.Snapshot,
    ): BufferingState {
        val dwell = dwellSeconds(previous.positionSeconds, previous.lastTickAtSeconds, event)
        if (dwell > BufferingPolicy.STALL_PROMPT_SECONDS) {
            return stallPrompt(previous.positionSeconds, dwell, previous.lastTickAtSeconds, event)
        }
        return when {
            remaining > BufferingPolicy.MIN_REMAINING_BUFFER_SECONDS ->
                BufferingState.Playing(
                    remainingBufferSeconds = remaining,
                    positionSeconds = event.positionSeconds,
                    lastTickAtSeconds = event.tickAtSeconds,
                )

            remaining < BufferingPolicy.MIN_REMAINING_BUFFER_SECONDS ->
                BufferingState.Buffering(
                    bufferedSeconds = event.bufferedSeconds,
                    positionSeconds = event.positionSeconds,
                    lastTickAtSeconds = event.tickAtSeconds,
                )

            // 等于阈值：滞回不切换，只推进锚点时刻。
            else -> previous.copy(
                bufferedSeconds = event.bufferedSeconds,
                positionSeconds = event.positionSeconds,
                lastTickAtSeconds = event.tickAtSeconds,
            )
        }
    }

    /**
     * 卡顿提示分支：位置已前进即自动收起提示，按水位回归播放中 / 缓冲中；
     * 位置仍停留则延长已停留时长，不重置停留起始锚点。
     */
    private fun fromStallPrompt(
        previous: BufferingState.StallPrompt,
        remaining: Double,
        event: BufferingEvent.Snapshot,
    ): BufferingState {
        if (event.positionSeconds != previous.stalledPositionSeconds) {
            return byWaterLevel(remaining, event)
        }
        val stallDuration = event.tickAtSeconds - previous.stuckSinceSeconds
        return BufferingState.StallPrompt(
            stalledPositionSeconds = previous.stalledPositionSeconds,
            stallDurationSeconds = stallDuration,
            stuckSinceSeconds = previous.stuckSinceSeconds,
            lastTickAtSeconds = event.tickAtSeconds,
        )
    }

    /** 累计停留时长（秒）：位置未动为两次快照时刻差，位置前进则归零重新锚定。 */
    private fun dwellSeconds(
        previousPosition: Double,
        previousTick: Double,
        event: BufferingEvent.Snapshot,
    ): Double = if (event.positionSeconds == previousPosition) {
        event.tickAtSeconds - previousTick
    } else {
        0.0
    }

    /** 构造卡顿提示态：[stalledPosition] 卡住位置，[dwell] 本次累计停留，[stuckSince] 停留起始时刻。 */
    private fun stallPrompt(
        stalledPosition: Double,
        dwell: Double,
        stuckSince: Double,
        event: BufferingEvent.Snapshot,
    ): BufferingState.StallPrompt = BufferingState.StallPrompt(
        stalledPositionSeconds = stalledPosition,
        stallDurationSeconds = dwell,
        stuckSinceSeconds = stuckSince,
        lastTickAtSeconds = event.tickAtSeconds,
    )
}
