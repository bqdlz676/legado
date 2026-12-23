package io.legado.app.core.sync.delta.resume

/**
 * 断点续传状态机（纯 JVM 内核，零平台依赖）。
 *
 * 合法转移表（状态 × 事件）：
 * - IDLE + Start        → PARTIAL（偏移归零，全新会话）
 * - PARTIAL + ChunkReceived → PARTIAL（断点前移；越界回 0，负值钳 0）
 * - PARTIAL + Complete  → DONE
 * - PARTIAL + Fail      → FAILED（保留断点偏移）
 * - FAILED + Retry      → PARTIAL（从上次断点偏移继续；断点越界回 0）
 * - FAILED + Reset      → IDLE（偏移归零）
 * - DONE + Reset        → IDLE（偏移归零）
 * - 其余组合            → 非法转移：不改态、留原因。
 *
 * 边界口径：偏移越界（> 总长度）回 0 并留痕；负偏移钳到 0 并留痕；时间戳由 [nowMs] 入参
 * 提供，本件不读系统时钟、不联网、不起线程。
 */
object ResumeMachine {

    /**
     * 执行一次状态转移。
     *
     * @param current 当前状态；非法转移时原样保留。
     * @param event 触发事件。
     * @param currentOffset 当前断点偏移（0 起）。
     * @param bytes 本次分片字节数；仅 [ResumeEvent.ChunkReceived] 使用，其余事件忽略。
     * @param total 待传总字节数；<= 0 表示长度未知，不做越界上界校验，只钳负偏移。
     * @param nowMs 转移时间戳（毫秒）；只从入参取，写入结果的 atMs。
     * @return [ResumeResult.Transitioned] 或 [ResumeResult.Rejected]。
     */
    fun transition(
        current: ResumeState,
        event: ResumeEvent,
        currentOffset: Long,
        bytes: Long = 0L,
        total: Long,
        nowMs: Long,
    ): ResumeResult = when (current to event) {

        // 全新会话：偏移强制归零，不继承任何历史断点。
        ResumeState.IDLE to ResumeEvent.Start -> ResumeResult.Transitioned(
            newState = ResumeState.PARTIAL,
            offset = 0L,
            notes = listOf(ResumeNote.FreshStart),
            reason = "IDLE 启动新会话，进入传输中，断点归零",
            atMs = nowMs,
        )

        // 分片到达：断点前移，先做偏移规范化（越界回 0 / 负值钳 0），再落传输中态。
        ResumeState.PARTIAL to ResumeEvent.ChunkReceived -> {
            val raw = currentOffset + bytes
            val notes = mutableListOf<ResumeNote>()
            val offset = normalizeOffset(raw, total, notes)
            if (offset == raw && raw >= 0) {
                notes += ResumeNote.OffsetAdvanced
            }
            ResumeResult.Transitioned(
                newState = ResumeState.PARTIAL,
                offset = offset,
                notes = notes.toList(),
                reason = "收到分片 $bytes 字节，断点推进到 $offset",
                atMs = nowMs,
            )
        }

        // 收齐完成：保留当前偏移作最终进度，进入终态 DONE。
        ResumeState.PARTIAL to ResumeEvent.Complete -> ResumeResult.Transitioned(
            newState = ResumeState.DONE,
            offset = currentOffset,
            notes = listOf(ResumeNote.Completed),
            reason = "全部分片收齐，进入完成态",
            atMs = nowMs,
        )

        // 失败中断：保留当前偏移作断点，进入失败态，供后续 Retry 续传。
        ResumeState.PARTIAL to ResumeEvent.Fail -> ResumeResult.Transitioned(
            newState = ResumeState.FAILED,
            offset = currentOffset,
            notes = listOf(ResumeNote.Failed),
            reason = "传输失败，断点保留在 $currentOffset，可重试续传",
            atMs = nowMs,
        )

        // 失败重试：从上次断点继续；断点本身越界 / 为负时先规范化回 0 并留痕。
        ResumeState.FAILED to ResumeEvent.Retry -> {
            val notes = mutableListOf<ResumeNote>()
            val offset = normalizeOffset(currentOffset, total, notes)
            notes += ResumeNote.ResumedFromOffset
            ResumeResult.Transitioned(
                newState = ResumeState.PARTIAL,
                offset = offset,
                notes = notes.toList(),
                reason = "失败重试，从断点 ${currentOffset} 继续，规范后偏移 $offset",
                atMs = nowMs,
            )
        }

        // 失败态复位：丢弃断点回未开始态。
        ResumeState.FAILED to ResumeEvent.Reset -> ResumeResult.Transitioned(
            newState = ResumeState.IDLE,
            offset = 0L,
            notes = listOf(ResumeNote.ResetToIdle),
            reason = "失败态复位，断点丢弃，回到未开始",
            atMs = nowMs,
        )

        // 完成态复位：终态只允许复位，不允许再次分片或重试。
        ResumeState.DONE to ResumeEvent.Reset -> ResumeResult.Transitioned(
            newState = ResumeState.IDLE,
            offset = 0L,
            notes = listOf(ResumeNote.ResetToIdle),
            reason = "完成态复位，回到未开始，可发起新会话",
            atMs = nowMs,
        )

        // 非法转移：不改态、留原因；原因带上该态合法事件，便于上层定位触发错误。
        else -> ResumeResult.Rejected(
            state = current,
            reason = "非法转移：状态 $current 不接受事件 $event；" +
                "合法事件见状态机转移表（IDLE: Start；PARTIAL: ChunkReceived/Complete/Fail；" +
                "FAILED: Retry/Reset；DONE: Reset）",
        )
    }

    // ---- 内部实现 ----

    /**
     * 偏移规范化：负值钳到 0 并记 [ResumeNote.NegativeOffsetClamped]；超出总长度回 0 并记
     * [ResumeNote.OffsetOutOfBoundReset]；total <= 0 视为长度未知，跳过上界校验。
     */
    private fun normalizeOffset(
        offset: Long,
        total: Long,
        notes: MutableList<ResumeNote>,
    ): Long {
        if (offset < 0) {
            notes += ResumeNote.NegativeOffsetClamped
            return 0L
        }
        if (total > 0 && offset > total) {
            notes += ResumeNote.OffsetOutOfBoundReset
            return 0L
        }
        return offset
    }
}
