package io.legado.app.ui.video

import kotlin.math.abs

/**
 * 播放进度与续播恢复的纯函数迁移器（不接播放器实例、不碰 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕所有「态 × 事件 → 下一态 + 是否落盘」的裁决收口在 [reduce]：续播位置越界钳到边界、
 * 进度保存节流（最小间隔 + 最小位移）、出错保留进度、重复恢复同一位置幂等、时长未知时把续播位置延迟到
 * 时长确定后裁决。接线层只翻译事件与执行 [ResumeAction]，不得自改状态。
 *
 * 〔纯净度承诺〕纯函数簇：无 IO、无随机、无可变全局；同一 `(state, event)` 多次归并必得同一结果。
 * 时间值由事件入参注入，本件不读系统时钟。非法迁移不抛异常，返回 [ResumeAction.Rejected] 且状态原样。
 */
object PlaybackResumeMachine {

    /** 初始态：未开始；`pendingResumeMs` 为持久化待恢复位置（无可传 null）。 */
    fun initial(pendingResumeMs: Long? = null): PlaybackResumeState =
        PlaybackResumeState.NotStarted(pendingResumeMs)

    /**
     * 纯函数归并：当前态 + 事件 → 下一态与落盘动作。
     *
     * 非法组合返回 [ResumeAction.Rejected]，[ReduceResult.next] 保持入参原态；本函数不抛任何异常。
     */
    fun reduce(state: PlaybackResumeState, event: PlaybackResumeEvent): ReduceResult = when (event) {
        is PlaybackResumeEvent.SourceReady -> onSourceReady(state, event)
        is PlaybackResumeEvent.DurationKnown -> onDurationKnown(state, event)
        PlaybackResumeEvent.Play -> onPlay(state)
        is PlaybackResumeEvent.Pause -> onPause(state, event)
        is PlaybackResumeEvent.PositionTick -> onTick(state, event)
        PlaybackResumeEvent.StartBuffering -> onStartBuffering(state)
        PlaybackResumeEvent.EndBuffering -> onEndBuffering(state)
        is PlaybackResumeEvent.Fail -> onFail(state, event)
        PlaybackResumeEvent.Complete -> onComplete(state)
        PlaybackResumeEvent.Replay -> onReplay(state)
        PlaybackResumeEvent.Retry -> onRetry(state)
    }

    /** 资源就绪：裁决续播位置；时长未知先保留待裁决，时长已知则钳到边界。 */
    private fun onSourceReady(
        state: PlaybackResumeState,
        event: PlaybackResumeEvent.SourceReady,
    ): ReduceResult {
        val resume = clampPosition(event.storedResumeMs ?: 0L, event.durationMs)
        // 重复恢复同一位置幂等：就绪态收到同位置同时长的就绪事件，状态与动作均不变。
        if (state is PlaybackResumeState.Ready &&
            state.resumePositionMs == resume &&
            state.durationMs == event.durationMs
        ) {
            return ReduceResult(state, ResumeAction.Keep)
        }
        return when (state) {
            is PlaybackResumeState.NotStarted,
            is PlaybackResumeState.Failed,
            is PlaybackResumeState.Completed,
            is PlaybackResumeState.Ready ->
                ReduceResult(
                    PlaybackResumeState.Ready(resume, event.durationMs),
                    ResumeAction.Keep,
                )

            else -> reject(state, event)
        }
    }

    /** 时长回填：此前延迟裁决的位置在此钳制；未开始态只登记待恢复位置，继续等待就绪。 */
    private fun onDurationKnown(
        state: PlaybackResumeState,
        event: PlaybackResumeEvent.DurationKnown,
    ): ReduceResult {
        val duration = event.durationMs
        val next: PlaybackResumeState = when (state) {
            is PlaybackResumeState.NotStarted -> state
            is PlaybackResumeState.Ready ->
                PlaybackResumeState.Ready(clampPosition(state.resumePositionMs, duration), duration)

            is PlaybackResumeState.Playing ->
                state.copy(
                    positionMs = clampPosition(state.positionMs, duration),
                    savedPositionMs = clampPosition(state.savedPositionMs, duration),
                    durationMs = duration,
                )

            is PlaybackResumeState.Paused ->
                state.copy(
                    positionMs = clampPosition(state.positionMs, duration),
                    savedPositionMs = clampPosition(state.savedPositionMs, duration),
                    durationMs = duration,
                )

            is PlaybackResumeState.Buffering ->
                state.copy(
                    positionMs = clampPosition(state.positionMs, duration),
                    savedPositionMs = clampPosition(state.savedPositionMs, duration),
                    durationMs = duration,
                )

            is PlaybackResumeState.Failed ->
                state.copy(
                    positionMs = clampPosition(state.positionMs, duration),
                    savedPositionMs = clampPosition(state.savedPositionMs, duration),
                    durationMs = duration,
                )

            is PlaybackResumeState.Completed ->
                state.copy(
                    endPositionMs = clampPosition(state.endPositionMs, duration),
                    resumable = resumableAt(clampPosition(state.endPositionMs, duration), duration),
                    durationMs = duration,
                )
        }
        return ReduceResult(next, ResumeAction.Keep)
    }

    /** 开始播放：就绪 / 暂停 / 缓冲可进入播放中；出错与已结束须先走重试 / 重播。 */
    private fun onPlay(state: PlaybackResumeState): ReduceResult = when (state) {
        is PlaybackResumeState.Ready ->
            ReduceResult(
                PlaybackResumeState.Playing(
                    positionMs = state.resumePositionMs,
                    savedPositionMs = state.resumePositionMs,
                    lastSavedAtMs = -1L,
                    durationMs = state.durationMs,
                ),
                ResumeAction.Keep,
            )

        is PlaybackResumeState.Paused ->
            ReduceResult(
                PlaybackResumeState.Playing(
                    state.positionMs, state.savedPositionMs, state.lastSavedAtMs, state.durationMs,
                ),
                ResumeAction.Keep,
            )

        is PlaybackResumeState.Buffering ->
            ReduceResult(
                PlaybackResumeState.Playing(
                    state.positionMs, state.savedPositionMs, state.lastSavedAtMs, state.durationMs,
                ),
                ResumeAction.Keep,
            )

        else -> reject(state, PlaybackResumeEvent.Play)
    }

    /** 暂停：显式保存时机，当前位置无条件落盘（不走节流）。 */
    private fun onPause(
        state: PlaybackResumeState,
        event: PlaybackResumeEvent.Pause,
    ): ReduceResult = when (state) {
        is PlaybackResumeState.Playing -> {
            val paused = PlaybackResumeState.Paused(
                positionMs = state.positionMs,
                savedPositionMs = state.positionMs,
                lastSavedAtMs = event.atTimeMs,
                durationMs = state.durationMs,
            )
            ReduceResult(paused, ResumeAction.SavePosition(paused.positionMs))
        }

        is PlaybackResumeState.Buffering -> {
            val paused = PlaybackResumeState.Paused(
                positionMs = state.positionMs,
                savedPositionMs = state.positionMs,
                lastSavedAtMs = event.atTimeMs,
                durationMs = state.durationMs,
            )
            ReduceResult(paused, ResumeAction.SavePosition(paused.positionMs))
        }

        else -> reject(state, event)
    }

    /** 进度回调：播放中按节流闸门裁决是否落盘；缓冲期只更新位置不落盘。 */
    private fun onTick(
        state: PlaybackResumeState,
        event: PlaybackResumeEvent.PositionTick,
    ): ReduceResult {
        val duration = state.durationMsOf()
        val position = clampPosition(event.positionMs, duration)
        return when (state) {
            is PlaybackResumeState.Playing -> {
                val pass = throttlePass(state.savedPositionMs, state.lastSavedAtMs, position, event.atTimeMs)
                if (pass) {
                    ReduceResult(
                        PlaybackResumeState.Playing(position, position, event.atTimeMs, duration),
                        ResumeAction.SavePosition(position),
                    )
                } else {
                    ReduceResult(
                        PlaybackResumeState.Playing(position, state.savedPositionMs, state.lastSavedAtMs, duration),
                        ResumeAction.Keep,
                    )
                }
            }

            is PlaybackResumeState.Buffering ->
                ReduceResult(
                    PlaybackResumeState.Buffering(position, state.savedPositionMs, state.lastSavedAtMs, duration),
                    ResumeAction.Keep,
                )

            else -> reject(state, event)
        }
    }

    /** 进入缓冲：仅播放中可转入。 */
    private fun onStartBuffering(state: PlaybackResumeState): ReduceResult = when (state) {
        is PlaybackResumeState.Playing ->
            ReduceResult(
                PlaybackResumeState.Buffering(
                    state.positionMs, state.savedPositionMs, state.lastSavedAtMs, state.durationMs,
                ),
                ResumeAction.Keep,
            )

        else -> reject(state, PlaybackResumeEvent.StartBuffering)
    }

    /** 缓冲结束：回到播放中。 */
    private fun onEndBuffering(state: PlaybackResumeState): ReduceResult = when (state) {
        is PlaybackResumeState.Buffering ->
            ReduceResult(
                PlaybackResumeState.Playing(
                    state.positionMs, state.savedPositionMs, state.lastSavedAtMs, state.durationMs,
                ),
                ResumeAction.Keep,
            )

        else -> reject(state, PlaybackResumeEvent.EndBuffering)
    }

    /** 出错：保留出错前位置与落盘位置，错误不清进度；动作保持不落盘。 */
    private fun onFail(
        state: PlaybackResumeState,
        event: PlaybackResumeEvent.Fail,
    ): ReduceResult = when (state) {
        is PlaybackResumeState.Ready ->
            ReduceResult(
                PlaybackResumeState.Failed(event.reason, state.resumePositionMs, state.resumePositionMs, -1L, state.durationMs),
                ResumeAction.Keep,
            )

        is PlaybackResumeState.Playing ->
            ReduceResult(
                PlaybackResumeState.Failed(event.reason, state.positionMs, state.savedPositionMs, state.lastSavedAtMs, state.durationMs),
                ResumeAction.Keep,
            )

        is PlaybackResumeState.Paused ->
            ReduceResult(
                PlaybackResumeState.Failed(event.reason, state.positionMs, state.savedPositionMs, state.lastSavedAtMs, state.durationMs),
                ResumeAction.Keep,
            )

        is PlaybackResumeState.Buffering ->
            ReduceResult(
                PlaybackResumeState.Failed(event.reason, state.positionMs, state.savedPositionMs, state.lastSavedAtMs, state.durationMs),
                ResumeAction.Keep,
            )

        is PlaybackResumeState.NotStarted ->
            ReduceResult(
                PlaybackResumeState.Failed(event.reason, 0L, 0L, -1L, null),
                ResumeAction.Keep,
            )

        is PlaybackResumeState.Failed ->
            ReduceResult(state.copy(reason = event.reason), ResumeAction.Keep)

        is PlaybackResumeState.Completed -> reject(state, event)
    }

    /** 自然结束：按距片尾余量裁决是否可续播；时长未知保守判不可续播。 */
    private fun onComplete(state: PlaybackResumeState): ReduceResult = when (state) {
        is PlaybackResumeState.Playing,
        is PlaybackResumeState.Paused,
        is PlaybackResumeState.Buffering -> {
            val position = clampPosition(currentPositionOf(state), state.durationMsOf())
            ReduceResult(
                PlaybackResumeState.Completed(
                    resumable = resumableAt(position, state.durationMsOf()),
                    endPositionMs = position,
                    durationMs = state.durationMsOf(),
                ),
                ResumeAction.Keep,
            )
        }

        else -> reject(state, PlaybackResumeEvent.Complete)
    }

    /** 重播：已结束态回到就绪，起播位置归零。 */
    private fun onReplay(state: PlaybackResumeState): ReduceResult = when (state) {
        is PlaybackResumeState.Completed ->
            ReduceResult(PlaybackResumeState.Ready(0L, state.durationMs), ResumeAction.Keep)

        else -> reject(state, PlaybackResumeEvent.Replay)
    }

    /** 出错后重试：以最近落盘位置作为待恢复位置，钳到边界后回到就绪。 */
    private fun onRetry(state: PlaybackResumeState): ReduceResult = when (state) {
        is PlaybackResumeState.Failed ->
            ReduceResult(
                PlaybackResumeState.Ready(
                    resumePositionMs = clampPosition(state.savedPositionMs, state.durationMs),
                    durationMs = state.durationMs,
                ),
                ResumeAction.Keep,
            )

        else -> reject(state, PlaybackResumeEvent.Retry)
    }

    /** 位置钳制：负值归 0；时长未知原样保留（延迟裁决）；零时长 / 负时长归 0；已知时长钳到 `[0, duration-1]`。 */
    private fun clampPosition(position: Long, durationMs: Long?): Long {
        val nonNegative = if (position < 0L) 0L else position
        val duration = durationMs ?: return nonNegative
        if (duration <= 0L) return 0L
        return nonNegative.coerceIn(0L, duration - 1L)
    }

    /** 节流闸门：位移达到最小位移，且距上次落盘达到最小间隔（未落过盘则间隔不拦）。 */
    private fun throttlePass(
        savedPosition: Long,
        lastSavedAt: Long,
        newPosition: Long,
        now: Long,
    ): Boolean {
        if (abs(newPosition - savedPosition) < PlaybackResumePolicy.MIN_SAVE_DISPLACEMENT_MS) return false
        if (lastSavedAt >= 0L && now - lastSavedAt < PlaybackResumePolicy.MIN_SAVE_INTERVAL_MS) return false
        return true
    }

    /** 距片尾余量之外才算可续播；时长未知或零时长保守判不可续播。 */
    private fun resumableAt(position: Long, durationMs: Long?): Boolean {
        val duration = durationMs ?: return false
        if (duration <= 0L) return false
        return position < duration - PlaybackResumePolicy.ENDING_MARGIN_MS
    }

    private fun currentPositionOf(state: PlaybackResumeState): Long = when (state) {
        is PlaybackResumeState.Playing -> state.positionMs
        is PlaybackResumeState.Paused -> state.positionMs
        is PlaybackResumeState.Buffering -> state.positionMs
        is PlaybackResumeState.Failed -> state.positionMs
        is PlaybackResumeState.Ready -> state.resumePositionMs
        is PlaybackResumeState.NotStarted -> state.pendingResumeMs ?: 0L
        is PlaybackResumeState.Completed -> state.endPositionMs
    }

    private fun PlaybackResumeState.durationMsOf(): Long? = when (this) {
        is PlaybackResumeState.NotStarted -> null
        is PlaybackResumeState.Ready -> durationMs
        is PlaybackResumeState.Playing -> durationMs
        is PlaybackResumeState.Paused -> durationMs
        is PlaybackResumeState.Buffering -> durationMs
        is PlaybackResumeState.Failed -> durationMs
        is PlaybackResumeState.Completed -> durationMs
    }

    private fun reject(state: PlaybackResumeState, event: PlaybackResumeEvent): ReduceResult =
        ReduceResult(state, ResumeAction.Rejected("非法迁移：$state 不接受事件 $event"))
}
