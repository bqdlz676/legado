package io.legado.app.ui.video

import kotlin.math.abs

/**
 * 字幕时序对齐的纯函数裁决器（不接播放器实例、不碰字幕解析器与 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕所有「态 × 事件 → 下一态 + 是否上屏」的裁决收口在 [reduce]：按当前播放位置求命中段、
 * 段间间隙判无字幕、部分重叠段取起始最早者、跨段相接按半开区间归属、整体偏移阈值内生效超限拒绝、
 * 负时间 / 零时长 / 空段表 / 位置越界一律显式拒绝，同一位置重复查询幂等。接线层只翻译事件与执行
 * [SyncAction]，不得自改状态。
 *
 * 〔纯净度承诺〕纯函数簇：无 IO、无随机、无可变全局；同一 `(state, event)` 多次归并必得同一结果。
 * 时间值由事件入参注入，本件不读系统时钟。非法输入不抛异常，返回拒绝态 / [SyncAction.Rejected]。
 */
object SubtitleSynchronizer {

    /** 初始态：无段表、偏移为 0、尚无查询位置。 */
    fun initial(): SubtitleSyncState =
        SubtitleSyncState.NoSubtitle(positionMs = 0L, cues = emptyList(), offsetMs = 0L)

    /**
     * 纯函数归并：当前态 + 事件 → 下一态与上屏动作。
     *
     * 非法组合返回 [SyncAction.Rejected]，[SyncResult.next] 保持入参原态；本函数不抛任何异常。
     */
    fun reduce(state: SubtitleSyncState, event: SubtitleSyncEvent): SyncResult = when (event) {
        is SubtitleSyncEvent.CuesLoaded -> onCuesLoaded(state, event)
        is SubtitleSyncEvent.Query -> onQuery(state, event)
        is SubtitleSyncEvent.ApplyOffset -> onApplyOffset(state, event)
        SubtitleSyncEvent.ResetOffset -> onResetOffset(state)
        is SubtitleSyncEvent.Fail -> onFail(state, event)
    }

    /**
     * 段表就绪：先逐段校验时间合法性，再查完全重合冲突；空表直接落无字幕态。
     * 本事件是冻结态（拒绝 / 失败）的恢复入口：重新加载一份合法段表即退出冻结，旧段表被整体替换。
     */
    private fun onCuesLoaded(
        state: SubtitleSyncState,
        event: SubtitleSyncEvent.CuesLoaded,
    ): SyncResult {
        if (event.cues.isEmpty()) {
            val next = SubtitleSyncState.NoSubtitle(
                positionMs = 0L,
                cues = emptyList(),
                offsetMs = state.offsetMs,
            )
            return SyncResult(next, SyncAction.Keep)
        }
        val timeFault = validateTimeRange(event.cues)
        if (timeFault != null) {
            val next = SubtitleSyncState.OutOfBounds(timeFault, state.cues, state.offsetMs)
            return SyncResult(next, SyncAction.Rejected(timeFault))
        }
        val overlapFault = detectDuplicateOverlap(event.cues)
        if (overlapFault != null) {
            val next = SubtitleSyncState.OverlapRejected(overlapFault, state.cues, state.offsetMs)
            return SyncResult(next, SyncAction.Rejected(overlapFault))
        }
        val sorted = event.cues.sortedWith(compareBy({ it.startMs }, { it.textKey }))
        val next = SubtitleSyncState.Adjusting(
            offsetMs = state.offsetMs,
            cues = sorted,
            positionMs = null,
        )
        return SyncResult(next, SyncAction.Keep)
    }

    /** 位置查询：拒绝 / 失败态冻结；先查位置越界，再按当前偏移在段表中取命中段。 */
    private fun onQuery(
        state: SubtitleSyncState,
        event: SubtitleSyncEvent.Query,
    ): SyncResult {
        if (isFrozen(state)) {
            val reason = frozenReason(state)
            return SyncResult(state, SyncAction.Rejected(reason))
        }
        val position = event.positionMs
        if (position < 0L) {
            val reason = SyncRejectReason.PositionOutOfBounds(position, "查询位置为负")
            val next = SubtitleSyncState.OutOfBounds(reason, state.cues, state.offsetMs)
            return SyncResult(next, SyncAction.Rejected(reason))
        }
        if (state.cues.isEmpty()) {
            val next = SubtitleSyncState.NoSubtitle(position, state.cues, state.offsetMs)
            return SyncResult(next, SyncAction.Keep)
        }
        val tailEnd = state.cues.maxOf { it.endMs } + state.offsetMs
        if (position > tailEnd) {
            val reason = SyncRejectReason.PositionOutOfBounds(position, "晚于末段结束")
            val next = SubtitleSyncState.OutOfBounds(reason, state.cues, state.offsetMs)
            return SyncResult(next, SyncAction.Rejected(reason))
        }
        val hits = selectHits(state.cues, position, state.offsetMs)
        val next = when {
            hits.isEmpty() ->
                SubtitleSyncState.NoSubtitle(position, state.cues, state.offsetMs)
            else ->
                SubtitleSyncState.Aligned(hits.first(), position, state.cues, state.offsetMs)
        }
        val action = if (next is SubtitleSyncState.Aligned) {
            SyncAction.ShowCue(next.cue)
        } else {
            SyncAction.Keep
        }
        return SyncResult(next, action)
    }

    /** 偏移校正：阈值内（含边界值）生效进入偏移中；超限拒绝，既有偏移与段表原样保留。 */
    private fun onApplyOffset(
        state: SubtitleSyncState,
        event: SubtitleSyncEvent.ApplyOffset,
    ): SyncResult {
        if (isFrozen(state)) {
            val reason = frozenReason(state)
            return SyncResult(state, SyncAction.Rejected(reason))
        }
        val limit = SubtitleSyncPolicy.MAX_OFFSET_MS
        if (abs(event.offsetMs) > limit) {
            val reason = SyncRejectReason.OffsetOutOfBounds(event.offsetMs, limit)
            val next = SubtitleSyncState.OutOfBounds(reason, state.cues, state.offsetMs)
            return SyncResult(next, SyncAction.Rejected(reason))
        }
        val next = SubtitleSyncState.Adjusting(
            offsetMs = event.offsetMs,
            cues = state.cues,
            positionMs = currentPosition(state),
        )
        return SyncResult(next, SyncAction.Keep)
    }

    /** 复位偏移为 0；段表与最近查询位置保留。 */
    private fun onResetOffset(state: SubtitleSyncState): SyncResult {
        if (isFrozen(state)) {
            val reason = frozenReason(state)
            return SyncResult(state, SyncAction.Rejected(reason))
        }
        val next = SubtitleSyncState.Adjusting(
            offsetMs = 0L,
            cues = state.cues,
            positionMs = currentPosition(state),
        )
        return SyncResult(next, SyncAction.Keep)
    }

    /** 字幕轨失败：进入失败态，保留触发前段表与偏移；后续查询 / 偏移请求冻结直到重新加载段表。 */
    private fun onFail(
        state: SubtitleSyncState,
        event: SubtitleSyncEvent.Fail,
    ): SyncResult {
        val next = SubtitleSyncState.Failed(event.reason, state.cues, state.offsetMs)
        return SyncResult(next, SyncAction.Rejected(event.reason))
    }

    /** 逐段校验：负起始时间优先于零时长判定；返回首个问题段对应的原因码，合法返回 null。 */
    private fun validateTimeRange(cues: List<SubtitleCue>): SyncRejectReason? {
        for (cue in cues) {
            if (cue.startMs < 0L) {
                return SyncRejectReason.NegativeTime(
                    "段 ${cue.textKey} 起始 ${cue.startMs}ms 为负",
                )
            }
            if (cue.endMs <= cue.startMs) {
                return SyncRejectReason.ZeroDuration(
                    "段 ${cue.textKey} 时长非正：[${cue.startMs}, ${cue.endMs})",
                )
            }
            if (cue.textKey.isBlank()) {
                return SyncRejectReason.TrackFailure("存在文本键为空的段，起止 [${cue.startMs}, ${cue.endMs})")
            }
        }
        return null
    }

    /**
     * 完全重合冲突检测：同起同止的两段无法按「取先」消解，判重叠拒绝；部分重叠允许在查询时取起始最早者。
     */
    private fun detectDuplicateOverlap(cues: List<SubtitleCue>): SyncRejectReason? {
        val byInterval = cues.groupBy { it.startMs to it.endMs }
        for ((interval, group) in byInterval) {
            if (group.size > 1) {
                val keys = group.joinToString(",") { it.textKey }
                return SyncRejectReason.OverlapConflict(
                    "区间 [${interval.first}, ${interval.second}) 被多段占用：$keys",
                )
            }
        }
        return null
    }

    /**
     * 取位置命中的段：半开区间 `[start + offset, end + offset)`；多段命中时按起始升序、文本键升序排序，
     * 取第一位（重叠段取先）。排序保证同一位置重复查询结果幂等。
     */
    private fun selectHits(
        cues: List<SubtitleCue>,
        positionMs: Long,
        offsetMs: Long,
    ): List<SubtitleCue> {
        return cues.filter { inWindow(it, positionMs, offsetMs) }
            .sortedWith(compareBy({ it.startMs }, { it.textKey }))
    }

    /** 单段窗口判定：位置落在叠加偏移后的半开区间 `[start + offset, end + offset)` 内。 */
    private fun inWindow(cue: SubtitleCue, positionMs: Long, offsetMs: Long): Boolean {
        val shiftedStart = cue.startMs + offsetMs
        val shiftedEnd = cue.endMs + offsetMs
        return positionMs >= shiftedStart && positionMs < shiftedEnd
    }

    /** 冻结态：已被拒绝 / 失败的状态在段表重新加载前不接受查询与偏移变更。 */
    private fun isFrozen(state: SubtitleSyncState): Boolean = when (state) {
        is SubtitleSyncState.OutOfBounds,
        is SubtitleSyncState.OverlapRejected,
        is SubtitleSyncState.Failed -> true
        else -> false
    }

    /** 冻结态携带的原因码；非冻结态不会调用本函数。 */
    private fun frozenReason(state: SubtitleSyncState): SyncRejectReason = when (state) {
        is SubtitleSyncState.OutOfBounds -> state.reason
        is SubtitleSyncState.OverlapRejected -> state.reason
        is SubtitleSyncState.Failed -> state.reason
        else -> SyncRejectReason.UnknownFailure("状态未冻结却取冻结原因码")
    }

    /** 提取状态内最近一次查询位置；无查询位置的状态返回 null。 */
    private fun currentPosition(state: SubtitleSyncState): Long? = when (state) {
        is SubtitleSyncState.Aligned -> state.positionMs
        is SubtitleSyncState.NoSubtitle -> state.positionMs
        is SubtitleSyncState.Adjusting -> state.positionMs
        is SubtitleSyncState.OutOfBounds,
        is SubtitleSyncState.OverlapRejected,
        is SubtitleSyncState.Failed -> null
    }
}
